import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { categorias, contas, metas, orcamentos, perfis, regras, relatorios, transacoes } from '../api/recursos'
import type { FiltroTransacoes } from '../api/tipos'

/** Primeira parte da chave de cada consulta; invalidar por ela alcança todos os filtros e páginas. */
export type Recurso =
  | 'contas'
  | 'categorias'
  | 'regras'
  | 'transacoes'
  | 'perfis'
  | 'orcamentos'
  | 'metas'
  | 'relatorios'

/** O que o servidor calcula a partir das transações, e o que pode mudar esse cálculo. */
const CALCULADOS: readonly Recurso[] = ['orcamentos', 'relatorios']
const BASES: readonly Recurso[] = ['transacoes', 'categorias', 'contas', 'regras']

/** Junta os orçamentos e os relatórios quando a mudança mexe neles, para nenhuma tela precisar lembrar disso. */
export function comCalculados(recursos: readonly Recurso[]): Recurso[] {
  const mexeNeles = recursos.some((recurso) => BASES.includes(recurso))
  return [...new Set([...recursos, ...(mexeNeles ? CALCULADOS : [])])]
}

const chave = (recurso: Recurso, ...detalhes: unknown[]) => [recurso, ...detalhes]

export function useContas() {
  return useQuery({ queryKey: chave('contas'), queryFn: ({ signal }) => contas.listar(signal) })
}

export function useCategorias() {
  return useQuery({ queryKey: chave('categorias'), queryFn: ({ signal }) => categorias.listar(signal) })
}

export function useRegras() {
  return useQuery({ queryKey: chave('regras'), queryFn: ({ signal }) => regras.listar(signal) })
}

export function usePerfis() {
  return useQuery({ queryKey: chave('perfis'), queryFn: ({ signal }) => perfis.listar(signal) })
}

export function useTransacoes(filtro: FiltroTransacoes, pagina: number, habilitada: boolean) {
  return useQuery({
    queryKey: chave('transacoes', filtro, pagina),
    queryFn: ({ signal }) => transacoes.listar(filtro, pagina, signal),
    enabled: habilitada,
    placeholderData: keepPreviousData,
  })
}

export function useTemTransacoes() {
  return useQuery({ queryKey: chave('transacoes', 'existem'), queryFn: ({ signal }) => transacoes.existem(signal) })
}

export function useMetas() {
  return useQuery({ queryKey: chave('metas'), queryFn: ({ signal }) => metas.listar(signal) })
}

// As consultas de um mês não mostram o mês anterior enquanto carregam: os números seriam do mês errado.

export function useOrcamentos(mes: string) {
  return useQuery({ queryKey: chave('orcamentos', mes), queryFn: ({ signal }) => orcamentos.listar(mes, signal) })
}

export function useResumo(mes: string) {
  return useQuery({
    queryKey: chave('relatorios', 'resumo', mes),
    queryFn: ({ signal }) => relatorios.resumo(mes, signal),
  })
}

export function useGastosPorCategoria(mes: string) {
  return useQuery({
    queryKey: chave('relatorios', 'gastosPorCategoria', mes),
    queryFn: ({ signal }) => relatorios.gastosPorCategoria(mes, signal),
  })
}

export function useEvolucao(mes: string) {
  return useQuery({
    queryKey: chave('relatorios', 'evolucao', mes),
    queryFn: ({ signal }) => relatorios.evolucao(mes, signal),
  })
}

export function useMaioresEstabelecimentos(mes: string) {
  return useQuery({
    queryKey: chave('relatorios', 'maioresEstabelecimentos', mes),
    queryFn: ({ signal }) => relatorios.maioresEstabelecimentos(mes, signal),
  })
}
