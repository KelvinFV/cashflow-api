import { vi } from 'vitest'
import type { Autenticacao, Categoria, Conta, Pagina, Transacao } from '../api/tipos'

/** API simulada no fetch: os testes passam pelo cliente de verdade, sem rede. */
export interface Pedido {
  rota: string
  url: URL
  corpo: unknown
  /** Partes de um envio de arquivo. */
  partes?: { arquivo: File; dados: unknown }
  tipo: string | null
  autorizacao: string | null
}

export type Resposta = [status: number, corpo?: unknown]
export type Rotas = Record<string, (pedido: Pedido) => Resposta | Promise<Resposta>>

export const ANA: Autenticacao = {
  token: 'token-a',
  expiraEm: '2030-01-01T00:00:00Z',
  usuario: { id: 1, nome: 'Ana', email: 'ana@exemplo.com' },
}
export const BIA: Autenticacao = {
  token: 'token-b',
  expiraEm: '2030-01-01T00:00:00Z',
  usuario: { id: 2, nome: 'Bia', email: 'bia@exemplo.com' },
}
export const BANCO: Conta = { id: 5, nome: 'Banco', tipo: 'CORRENTE', criadoEm: '2026-01-01T00:00:00Z' }
export const MERCADO: Categoria = { id: 1, nome: 'Mercado' }
export const LAZER: Categoria = { id: 2, nome: 'Lazer' }
export const PADARIA: Transacao = {
  id: 9,
  data: '2026-01-10',
  descricao: 'Padaria',
  valorCentavos: -2590,
  conta: { id: 5, nome: 'Banco' },
  categoria: MERCADO,
  categoriaManual: false,
}

export function pagina(itens: Transacao[], outros: Partial<Pagina<Transacao>> = {}): Pagina<Transacao> {
  return { itens, pagina: 0, tamanho: 20, totalItens: itens.length, totalPaginas: itens.length ? 1 : 0, ...outros }
}

/** Resposta que só chega quando o teste mandar. */
export function respostaPresa() {
  let liberar: (resposta: Resposta) => void = () => {}
  const espera = new Promise<Resposta>((resolver) => (liberar = resolver))
  return { espera, liberar: (...resposta: Resposta) => liberar(resposta) }
}

async function lerPartes(formulario: FormData) {
  const dados = formulario.get('dados')
  return {
    arquivo: formulario.get('arquivo') as File,
    dados: dados instanceof Blob ? (JSON.parse(await dados.text()) as unknown) : undefined,
  }
}

/** Troque uma rota a qualquer momento por `api.rotas`. Rota ausente devolve 404. */
export function simularApi(iniciais: Rotas = {}) {
  const pedidos: Pedido[] = []
  const rotas: Rotas = {
    'GET /api/contas': () => [200, [BANCO]],
    'GET /api/categorias': () => [200, [LAZER, MERCADO]],
    'GET /api/regras': () => [200, []],
    'GET /api/transacoes': () => [200, pagina([PADARIA])],
    ...iniciais,
  }
  vi.spyOn(globalThis, 'fetch').mockImplementation(async (entrada, opcoes) => {
    const url = new URL(String(entrada))
    const pedido: Pedido = {
      rota: `${opcoes?.method} ${url.pathname}`,
      url,
      corpo: typeof opcoes?.body === 'string' ? JSON.parse(opcoes.body) : undefined,
      partes: opcoes?.body instanceof FormData ? await lerPartes(opcoes.body) : undefined,
      tipo: new Headers(opcoes?.headers).get('Content-Type'),
      autorizacao: new Headers(opcoes?.headers).get('Authorization'),
    }
    pedidos.push(pedido)
    const [status, corpo] = (await rotas[pedido.rota]?.(pedido)) ?? [404, { detail: 'Recurso não encontrado.' }]
    return new Response(status === 204 ? null : JSON.stringify(corpo), { status })
  })
  return { rotas, pedidos, enviados: (rota: string) => pedidos.filter((pedido) => pedido.rota === rota) }
}
