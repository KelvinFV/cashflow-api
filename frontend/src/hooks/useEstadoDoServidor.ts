import { useSyncExternalStore } from 'react'
import { servidor, type EstadoDoServidor } from '../api/servidor'

export function useEstadoDoServidor(): EstadoDoServidor {
  return useSyncExternalStore(servidor.assinar, servidor.estado)
}
