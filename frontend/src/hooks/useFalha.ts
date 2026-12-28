import type { UseQueryResult } from '@tanstack/react-query'
import { useState } from 'react'

export type ConsultaComFalha = Pick<UseQueryResult, 'error' | 'isFetching' | 'refetch'>

/**
 * A falha de uma consulta, também enquanto ela tenta de novo. Sem dados, o TanStack Query apaga o erro ao
 * recomeçar; se o aviso sumisse junto, levaria embora o botão que está com o foco.
 */
export function useFalha(consulta: UseQueryResult<unknown>): ConsultaComFalha | null {
  const { error, errorUpdatedAt, isError, isFetching, isPending, refetch } = consulta
  const [ultima, setUltima] = useState<{ error: Error | null; em: number }>({ error: null, em: 0 })

  if (isError) {
    if (ultima.error !== error || ultima.em !== errorUpdatedAt) setUltima({ error, em: errorUpdatedAt })
    return { error, isFetching, refetch }
  }
  // O horário separa esta consulta da de outro mês, que pode ter falhado antes e agora está carregando.
  const tentandoDeNovo = isPending && ultima.em > 0 && ultima.em === errorUpdatedAt
  return tentandoDeNovo ? { error: ultima.error, isFetching, refetch } : null
}
