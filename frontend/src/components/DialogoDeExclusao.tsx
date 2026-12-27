import type { ReactNode } from 'react'
import { mensagemDoErro } from '../api/erros'
import type { Recurso } from '../hooks/consultas'
import { useAcao } from '../hooks/useAcao'
import { Dialogo } from './Dialogo'
import { MensagemDeErro } from './Mensagens'

interface Props {
  titulo: string
  excluir: () => Promise<void>
  invalida: readonly Recurso[]
  onFechar: () => void
  onConcluido: () => void
  children: ReactNode
}

export function DialogoDeExclusao({ titulo, excluir, invalida, onFechar, onConcluido, children }: Props) {
  const { executar, enviando, erro } = useAcao({ enviar: excluir, invalida, aoConcluir: onConcluido })

  return (
    <Dialogo titulo={titulo} ocupado={enviando} onFechar={onFechar}>
      <div className="dialogo-texto">{children}</div>
      <MensagemDeErro>{erro && !enviando ? mensagemDoErro(erro) : undefined}</MensagemDeErro>
      <div className="dialogo-acoes">
        <button type="button" className="botao" disabled={enviando} onClick={onFechar}>
          Cancelar
        </button>
        <button type="button" className="botao botao-perigo" disabled={enviando} onClick={() => executar()}>
          {enviando ? 'Apagando…' : 'Apagar'}
        </button>
      </div>
    </Dialogo>
  )
}
