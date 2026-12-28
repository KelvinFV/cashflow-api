import { readdirSync, readFileSync } from 'node:fs'
import { join, resolve } from 'node:path'
import type { Plugin } from 'vite'
import { EXTRATOS_DE_EXEMPLO, PASTA_DOS_EXEMPLOS } from '../src/utils/exemplos.ts'

const ORIGEM = resolve(import.meta.dirname, '../..', PASTA_DOS_EXEMPLOS)

/** Os bytes seguem como estão: a codificação de cada extrato é diferente de propósito. */
function lerExemplo(arquivo: string): Buffer {
  // A leitura no Windows aceitaria maiúsculas trocadas, que falhariam no Linux; a lista da pasta não aceita.
  if (!readdirSync(ORIGEM).includes(arquivo)) throw new Error(`O extrato de exemplo ${arquivo} não está em ${ORIGEM}.`)
  return readFileSync(join(ORIGEM, arquivo))
}

/** Publica os extratos de samples/ junto com o site, sem uma segunda cópia no git. */
export function extratosDeExemplo(): Plugin {
  return {
    name: 'cashflow-extratos-de-exemplo',
    generateBundle() {
      for (const { arquivo } of EXTRATOS_DE_EXEMPLO) {
        this.emitFile({ type: 'asset', fileName: `${PASTA_DOS_EXEMPLOS}/${arquivo}`, source: lerExemplo(arquivo) })
      }
    },
    configureServer({ config, middlewares }) {
      for (const { arquivo } of EXTRATOS_DE_EXEMPLO) {
        middlewares.use(`${config.base}${PASTA_DOS_EXEMPLOS}/${arquivo}`, (_, resposta) => {
          resposta.setHeader('Content-Type', 'text/csv')
          resposta.end(lerExemplo(arquivo))
        })
      }
    },
  }
}

export function montarPolitica(urlDaApi: string): string {
  return [
    "default-src 'none'",
    "script-src 'self'",
    "style-src 'self'",
    "img-src 'self'",
    `connect-src 'self' ${new URL(urlDaApi).origin}`,
    "base-uri 'none'",
    "form-action 'none'",
  ].join('; ')
}

/**
 * Só no build: em desenvolvimento, o Vite injeta scripts e estilos na página. O GitHub Pages não deixa definir
 * cabeçalhos, por isso a política vai em uma meta tag, antes de tudo o que ela precisa controlar.
 * Uma meta tag não aceita frame-ancestors: o navegador ignora essa diretiva fora do cabeçalho. Por isso, esta política
 * não impede que outro site mostre o CashFlow dentro de um iframe.
 */
export function politicaDeSeguranca(urlDaApi: string | undefined): Plugin {
  return {
    name: 'cashflow-politica-de-seguranca',
    apply: 'build',
    transformIndexHtml: () =>
      urlDaApi
        ? [
            {
              tag: 'meta',
              attrs: { 'http-equiv': 'Content-Security-Policy', content: montarPolitica(urlDaApi) },
              injectTo: 'head-prepend',
            },
          ]
        : [],
  }
}
