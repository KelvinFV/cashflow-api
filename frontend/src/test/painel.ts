import { render, screen, within } from '@testing-library/react'
import { createElement } from 'react'
import type { GastoDaCategoria, GastosPorCategoria, Movimento, Orcamento } from '../api/tipos'
import { App } from '../App'
import { orcamento, simularApi, type Pedido, type Resposta, type Rotas } from './api'

/** Rotas, dados e passos comuns aos testes do Painel. */
export const RESUMO = 'GET /api/relatorios/resumo'
export const GASTOS = 'GET /api/relatorios/gastos-por-categoria'
export const EVOLUCAO = 'GET /api/relatorios/evolucao'
export const ESTABELECIMENTOS = 'GET /api/relatorios/maiores-estabelecimentos'
export const ORCAMENTOS = 'GET /api/orcamentos'
export const TRANSACOES = 'GET /api/transacoes'

/** Título de cada bloco e a rota que o alimenta. */
export const BLOCOS = [
  ['Resumo do mês', RESUMO],
  ['Gastos por categoria', GASTOS],
  ['Onde você mais gastou', ESTABELECIMENTOS],
  ['Receitas e despesas mês a mês', EVOLUCAO],
  ['Orçamentos do mês', ORCAMENTOS],
] as const

/** Uma consulta se repete uma vez, depois de um segundo, antes de mostrar a falha. */
export const COM_REPETICAO = { timeout: 4000 }

export const bloco = (name: string) => within(screen.getByRole('region', { name }))

/** Os blocos só aparecem depois da resposta que diz se a pessoa tem transações. */
export const blocosNaTela = () => screen.findByRole('region', { name: 'Orçamentos do mês' }, COM_REPETICAO)

export const mesPedido = ({ url }: Pedido) => url.searchParams.get('mes') ?? ''

export function abrirPainel(rotas: Rotas = {}) {
  const api = simularApi(rotas)
  render(createElement(App))
  return api
}

/** `quantas` categorias, da maior para a menor, como a API devolve. */
export function categoriasComGasto(quantas: number): GastoDaCategoria[] {
  return Array.from({ length: quantas }, (_, i) => ({
    categoria: { id: i + 1, nome: `Categoria ${i + 1}` },
    totalCentavos: 100_000 - i * 1_000,
    mediaCentavos: null,
  }))
}

export function gastos(categorias: GastoDaCategoria[], mes = '2026-12'): Resposta {
  const totalCentavos = categorias.reduce((soma, categoria) => soma + categoria.totalCentavos, 0)
  return [200, { mes, totalCentavos, categorias } satisfies GastosPorCategoria]
}

export function movimento(mes: string, receitasCentavos: number, despesasCentavos: number): Movimento {
  return { mes, receitasCentavos, despesasCentavos, saldoCentavos: receitasCentavos - despesasCentavos }
}

/** Um orçamento por percentual, na ordem alfabética das categorias. */
export function orcamentosCom(...percentuais: number[]): Orcamento[] {
  return percentuais.map((percentual, i) =>
    orcamento({
      id: i + 1,
      categoria: { id: i + 1, nome: `Categoria ${i + 1}` },
      limiteCentavos: 10_000,
      gastoCentavos: percentual * 100,
      percentual,
      situacao: percentual >= 100 ? 'ESTOURADO' : percentual >= 80 ? 'ATENCAO' : 'OK',
    }),
  )
}
