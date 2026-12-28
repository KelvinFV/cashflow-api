import { execFile } from 'node:child_process'
import { readFileSync } from 'node:fs'
import { resolve } from 'node:path'
import { promisify } from 'node:util'
import { afterEach, beforeAll, describe, expect, it, vi } from 'vitest'
import { EXTRATOS_DE_EXEMPLO } from '../src/utils/exemplos'
import { montarPolitica, politicaDeSeguranca } from './site'

const RAIZ = resolve(import.meta.dirname, '..')
const API = 'https://api.exemplo.test:8443/base/v1/'
const original = (arquivo: string) => readFileSync(resolve(RAIZ, '../samples', arquivo))

const diretivas = (politica: string) =>
  Object.fromEntries(politica.split('; ').map((parte) => [parte.split(' ')[0], parte.split(' ').slice(1)]))

interface Saida {
  html: string
  arquivos: string[]
  exemplos: Record<string, string>
  htmlDoDev: string
  dev: Record<string, { status: number; tipo: string | null; base64: string }>
}

/**
 * O build e o servidor de verdade, com o vite.config.ts do projeto, em outro processo: o Vite não roda dentro do
 * jsdom. Nada é gravado em dist/, e o servidor fecha antes de o processo terminar.
 */
const ROTEIRO = `
  import { build, createServer } from 'vite'
  const { output } = await build({ logLevel: 'silent', build: { write: false } })
  const base64 = (fonte) => Buffer.from(fonte).toString('base64')
  const exemplos = {}
  for (const { fileName, source } of output) if (fileName.startsWith('samples/')) exemplos[fileName] = base64(source)
  const html = String(output.find(({ fileName }) => fileName === 'index.html').source)

  const servidor = await createServer({
    logLevel: 'silent',
    cacheDir: 'node_modules/.vite/teste-do-site',
    optimizeDeps: { noDiscovery: true, include: [] },
    server: { port: 0, strictPort: false, host: '127.0.0.1', watch: null },
  })
  const dev = {}
  let htmlDoDev
  try {
    await servidor.listen()
    const origem = 'http://127.0.0.1:' + servidor.httpServer.address().port + '/cashflow-api/'
    htmlDoDev = await (await fetch(origem, { headers: { Accept: 'text/html' } })).text()
    for (const nome of Object.keys(exemplos)) {
      const resposta = await fetch(origem + nome)
      dev[nome] = {
        status: resposta.status,
        tipo: resposta.headers.get('content-type'),
        base64: base64(await resposta.arrayBuffer()),
      }
    }
  } finally {
    await servidor.close()
  }
  process.stdout.write(JSON.stringify({ html, arquivos: output.map(({ fileName }) => fileName), exemplos, htmlDoDev, dev }))
`

describe('site gerado', () => {
  let saida: Saida

  beforeAll(async () => {
    const { stdout } = await promisify(execFile)(process.execPath, ['--input-type=module', '-e', ROTEIRO], {
      cwd: RAIZ,
      env: { ...process.env, NODE_ENV: '', VITEST: '', VITE_API_URL: API, VITE_DEMO: 'true' },
      maxBuffer: 32 * 1024 * 1024,
      timeout: 90_000,
    })
    saida = JSON.parse(stdout) as Saida
  }, 100_000)

  const politicaDoHtml = () => {
    const pagina = new DOMParser().parseFromString(saida.html, 'text/html')
    return { pagina, metas: [...pagina.querySelectorAll('meta[http-equiv="Content-Security-Policy"]')] }
  }

  it('leva a política em uma única meta, antes de qualquer script, estilo ou ícone', () => {
    const { pagina, metas } = politicaDoHtml()
    expect(metas).toHaveLength(1)
    expect(pagina.head.firstElementChild).toBe(metas[0])
    expect(metas[0]?.getAttribute('content')).toBe(montarPolitica(API))
  })

  it('só libera a origem da API, com a porta e sem o caminho', () => {
    const politica = diretivas(politicaDoHtml().metas[0]?.getAttribute('content') ?? '')
    expect(politica['connect-src']).toEqual(["'self'", 'https://api.exemplo.test:8443'])
  })

  it('não tem nada embutido na página, que a política bloquearia', () => {
    const { pagina } = politicaDoHtml()
    expect([...pagina.scripts].every((script) => script.src && !script.textContent?.trim())).toBe(true)
    expect(pagina.querySelectorAll('style, [style], [onload], [onclick]')).toHaveLength(0)
    expect(pagina.scripts.length).toBeGreaterThan(0)
  })

  it('publica só os extratos da lista, byte a byte', () => {
    expect(Object.keys(saida.exemplos).sort()).toEqual(EXTRATOS_DE_EXEMPLO.map(({ arquivo }) => `samples/${arquivo}`).sort())
    for (const { arquivo } of EXTRATOS_DE_EXEMPLO) {
      expect(saida.exemplos[`samples/${arquivo}`]).toBe(original(arquivo).toString('base64'))
    }
  })

  it('em desenvolvimento não há política, e os extratos saem iguais, como CSV', () => {
    expect(saida.htmlDoDev).toContain('id="root"')
    expect(saida.htmlDoDev).not.toContain('Content-Security-Policy')
    for (const { arquivo } of EXTRATOS_DE_EXEMPLO) {
      expect(saida.dev[`samples/${arquivo}`]).toEqual({
        status: 200,
        tipo: 'text/csv',
        base64: original(arquivo).toString('base64'),
      })
    }
  })
})

describe('extratos de samples/', () => {
  it.each(['banco-aurora.csv', 'banco-aurora-sobreposto.csv'])('%s continua em Latin-1 e com CRLF', (arquivo) => {
    const bytes = original(arquivo)
    expect(() => new TextDecoder('utf-8', { fatal: true }).decode(bytes)).toThrow()
    const texto = bytes.toString('latin1')
    expect(texto).toMatch(/[À-ÿ]/)
    expect(texto.replaceAll('\r\n', '')).not.toMatch(/[\r\n]/)
    expect(texto).toContain('\r\n')
  })

  it('cartao-horizonte.csv continua em UTF-8 e com LF', () => {
    const bytes = original('cartao-horizonte.csv')
    expect(new TextDecoder('utf-8', { fatal: true }).decode(bytes)).toMatch(/[À-ÿ]/)
    expect(bytes.includes('\r')).toBe(false)
  })
})

describe('plugin dos extratos com a lista errada', () => {
  afterEach(() => {
    vi.doUnmock('../src/utils/exemplos.ts')
    vi.resetModules()
  })

  async function gerarCom(...arquivos: string[]) {
    vi.resetModules()
    vi.doMock('../src/utils/exemplos.ts', () => ({
      PASTA_DOS_EXEMPLOS: 'samples',
      EXTRATOS_DE_EXEMPLO: arquivos.map((arquivo) => ({ arquivo, descricao: '' })),
    }))
    const { extratosDeExemplo } = await import('./site')
    const emitidos: { fileName: string; source: Uint8Array }[] = []
    const gerar = extratosDeExemplo().generateBundle as unknown as (this: unknown) => void
    return { emitidos, gerar: () => gerar.call({ emitFile: (arquivo: (typeof emitidos)[number]) => emitidos.push(arquivo) }) }
  }

  it.each([
    ['nome errado', 'banco-auroro.csv'],
    ['maiúsculas diferentes', 'Banco-Aurora.csv'],
    ['extensão em maiúsculas', 'banco-aurora.CSV'],
    ['arquivo ausente', 'nao-existe.csv'],
    ['caminho para fora da pasta', '../README.md'],
  ])('para o build com %s, dizendo qual arquivo falta', async (_, arquivo) => {
    const { gerar } = await gerarCom('banco-aurora.csv', arquivo)
    expect(gerar).toThrow(`O extrato de exemplo ${arquivo} não está em `)
  })

  it('publica em samples/ quando o nome confere', async () => {
    const { gerar, emitidos } = await gerarCom('cartao-horizonte.csv')
    gerar()
    expect(emitidos).toMatchObject([{ type: 'asset', fileName: 'samples/cartao-horizonte.csv' }])
  })
})

describe('política de segurança', () => {
  it.each([
    ['https://api.exemplo.test', 'https://api.exemplo.test'],
    ['https://api.exemplo.test/', 'https://api.exemplo.test'],
    ['https://api.exemplo.test:443/base', 'https://api.exemplo.test'],
    ['https://api.exemplo.test:8443/base/?a=1#b', 'https://api.exemplo.test:8443'],
    ['http://localhost:8080', 'http://localhost:8080'],
  ])('de %s libera só %s', (url, origem) => {
    expect(diretivas(montarPolitica(url))['connect-src']).toEqual(["'self'", origem])
  })

  it('nega tudo por padrão e não abre exceções', () => {
    const politica = montarPolitica(API)
    expect(politica).not.toMatch(/unsafe-|\*|data:|blob:/)
    expect(diretivas(politica)).toMatchObject({
      'default-src': ["'none'"],
      'script-src': ["'self'"],
      'style-src': ["'self'"],
      'base-uri': ["'none'"],
      'form-action': ["'none'"],
    })
  })

  it('só vale no build', () => {
    expect(politicaDeSeguranca(API).apply).toBe('build')
  })
})
