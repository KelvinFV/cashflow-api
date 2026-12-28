import type { EstadoDoServidor } from '../api/servidor'
import { useEstadoDoServidor } from '../hooks/useEstadoDoServidor'

const AVISOS: Record<EstadoDoServidor, string> = {
  normal: '',
  acordando: 'Acordando o servidor, pode levar até 1 minuto.',
  'sem-resposta': 'O servidor não respondeu: pode estar acordando ou fora do ar. Tentando de novo por até 1 minuto.',
}

export function AvisoDoServidor() {
  const aviso = AVISOS[useEstadoDoServidor()]
  return (
    <div role="status" className="aviso-servidor">
      {aviso && <p>{aviso}</p>}
    </div>
  )
}
