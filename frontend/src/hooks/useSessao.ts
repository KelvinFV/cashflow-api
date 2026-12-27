import { useSyncExternalStore } from 'react'
import { assinarSessao, estadoDaSessao } from '../api/sessao'

export function useSessao() {
  return useSyncExternalStore(assinarSessao, estadoDaSessao)
}
