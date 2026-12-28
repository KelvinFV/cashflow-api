import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { ANA, simularApi, type Rotas } from '../test/api'
import { ANALISE, extrato, LAYOUT, PREVIA, semRede } from '../test/importacao'
import { ServidorDormindo } from './erros'
import { contas, importacoes } from './recursos'
import { iniciarSessao } from './sessao'

const DADOS = { contaId: 5, layout: LAYOUT }
const LEITURA = { separador: 'VIRGULA', temCabecalho: null } as const
const RESULTADO = { gravadas: 1, duplicadas: 0, erros: 0, ignoradas: 1 }

const CONSULTAS = [
  {
    nome: 'análise',
    rota: 'POST /api/importacoes/analise',
    corpo: ANALISE,
    dados: undefined,
    enviar: (arquivo: File, signal?: AbortSignal) => importacoes.analisar(arquivo, undefined, signal),
  },
  {
    nome: 'análise refeita',
    rota: 'POST /api/importacoes/analise',
    corpo: ANALISE,
    dados: LEITURA,
    enviar: (arquivo: File, signal?: AbortSignal) => importacoes.analisar(arquivo, LEITURA, signal),
  },
  {
    nome: 'prévia',
    rota: 'POST /api/importacoes/previa',
    corpo: PREVIA,
    dados: DADOS,
    enviar: (arquivo: File, signal?: AbortSignal) => importacoes.prever(arquivo, DADOS, signal),
  },
]
const CONFIRMACAO = {
  nome: 'confirmação',
  rota: 'POST /api/importacoes',
  corpo: RESULTADO,
  dados: { ...DADOS, ignorar: [3] },
  enviar: (arquivo: File) => importacoes.gravar(arquivo, { ...DADOS, ignorar: [3] }),
}

describe('repetição enquanto o servidor acorda', () => {
  beforeEach(() => {
    vi.useFakeTimers({ toFake: ['setTimeout', 'clearTimeout', 'Date'] })
  })
  afterEach(() => {
    vi.useRealTimers()
  })

  /** Avança o relógio e deixa terminar as leituras de arquivo, que não dependem dele. */
  async function avancar(ms: number) {
    await vi.advanceTimersByTimeAsync(ms)
    for (let i = 0; i < 20; i++) await new Promise((resolver) => setImmediate(resolver))
  }

  describe.each(CONSULTAS)('$nome', ({ rota, corpo, dados, enviar }) => {
    it.each([502, 503, 504])('deveRepetirComOArquivoInteiroDepoisDeUm%i', async (status) => {
      const api = simularApi({ [rota]: () => [status] })
      const pedido = enviar(extrato())
      await avancar(0)
      expect(api.pedidos).toHaveLength(1)
      await avancar(4900)
      expect(api.pedidos).toHaveLength(1)

      api.rotas[rota] = () => [200, corpo]
      await avancar(200)
      await expect(pedido).resolves.toEqual(corpo)
      expect(api.pedidos).toHaveLength(2)
      for (const { partes } of api.pedidos) {
        expect(await partes?.arquivo.text()).toBe(await extrato().text())
        expect(partes?.dados).toEqual(dados)
      }
    })

    it('deveDesistirDepoisDeUmMinutoSemFalarEmGravacao', async () => {
      const api = simularApi({ [rota]: () => [503] })
      const falha = enviar(extrato()).catch((erro: unknown) => erro)
      for (let i = 0; i < 15; i++) await avancar(5000)
      const erro = await falha
      expect(erro).toBeInstanceOf(ServidorDormindo)
      expect((erro as Error).message).toMatch(/ainda está acordando/)
      expect(api.pedidos).toHaveLength(12)
    })

    it('naoDeveRepetirOErroDaPropriaApiNemAFaltaDeRede', async () => {
      const api = simularApi({ [rota]: () => [503, { detail: 'Tente mais tarde.' }] })
      const daApi = expect(enviar(extrato())).rejects.toThrow('Tente mais tarde.')
      await avancar(10_000)
      await daApi
      api.rotas[rota] = semRede
      const daRede = expect(enviar(extrato())).rejects.toThrow(/Não foi possível falar com o servidor/)
      await avancar(10_000)
      await daRede
      expect(api.pedidos).toHaveLength(2)
    })

    it('devePararDeRepetirQuandoCancelada', async () => {
      const api = simularApi({ [rota]: () => [502] })
      const controle = new AbortController()
      const falha = enviar(extrato(), controle.signal).catch((erro: unknown) => erro)
      await avancar(1000)
      controle.abort()
      await avancar(20_000)
      expect(await falha).toMatchObject({ name: 'AbortError' })
      expect(api.pedidos).toHaveLength(1)
    })
  })

  it.each([502, 503, 504])('nuncaDeveRepetirAConfirmacaoDepoisDeUm%i', async (status) => {
    const api = simularApi({ [CONFIRMACAO.rota]: () => [status] })
    const falha = expect(CONFIRMACAO.enviar(extrato())).rejects.toThrow(/pode ter sido gravada/)
    for (let i = 0; i < 15; i++) await avancar(5000)
    await falha
    expect(api.pedidos).toHaveLength(1)
  })
})

describe.each([...CONSULTAS, CONFIRMACAO])('envio da $nome', ({ rota, corpo, dados, enviar }) => {
  const rotas: Rotas = { [rota]: () => [200, corpo] }

  it('deveDeixarOContentTypeComONavegador', async () => {
    iniciarSessao(ANA)
    const api = simularApi(rotas)
    await enviar(extrato('março.csv'))
    expect(api.pedidos[0]).toMatchObject({ tipo: null, autorizacao: 'Bearer token-a' })
    expect(api.pedidos[0]?.partes?.arquivo.name).toBe('março.csv')

    const formulario = vi.mocked(fetch).mock.calls[0]?.[1]?.body as FormData
    expect([...formulario.keys()]).toEqual(dados ? ['arquivo', 'dados'] : ['arquivo'])
    // Sem o tipo na parte, a API responderia 415.
    if (dados) expect((formulario.get('dados') as Blob).type).toBe('application/json')
    expect(api.pedidos[0]?.partes?.dados).toEqual(dados)
  })

  it('deveTerMaisTempoQueUmaChamadaComum', async () => {
    const limite = vi.spyOn(AbortSignal, 'timeout')
    simularApi(rotas)
    await enviar(extrato())
    expect(limite.mock.calls).toEqual([[180_000]])
    await contas.listar()
    expect(limite).toHaveBeenLastCalledWith(90_000)
  })

  it('deveExplicarQuandoOTempoAcaba', async () => {
    vi.spyOn(AbortSignal, 'timeout').mockReturnValue(AbortSignal.abort())
    simularApi({ [rota]: semRede })
    await expect(enviar(extrato())).rejects.toThrow(rota === CONFIRMACAO.rota ? /pode ter sido gravada/ : /demorou demais/)
  })
})
