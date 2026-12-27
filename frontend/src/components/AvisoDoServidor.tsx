import { useSyncExternalStore } from 'react'
import { servidor } from '../api/servidor'

export function AvisoDoServidor() {
  const acordando = useSyncExternalStore(servidor.assinar, servidor.estaAcordando)
  return (
    <div role="status" className="aviso-servidor">
      {acordando && <p>Acordando o servidor, pode levar até 1 minuto.</p>}
    </div>
  )
}
