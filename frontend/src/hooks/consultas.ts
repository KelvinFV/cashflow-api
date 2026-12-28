import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { categorias, contas, perfis, regras, transacoes } from '../api/recursos'
import type { FiltroTransacoes } from '../api/tipos'

/** Primeira parte da chave de cada consulta; invalidar por ela alcança todos os filtros e páginas. */
export type Recurso = 'contas' | 'categorias' | 'regras' | 'transacoes' | 'perfis'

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
