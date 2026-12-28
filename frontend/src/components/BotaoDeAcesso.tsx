import { useId } from 'react'
import { useAcesso } from '../hooks/useAcesso'

interface Props {
  rotulo: string
  /** Rótulo durante o envio. */
  enviando: string
}

/** Envia o login ou o cadastro. Com uma visita em andamento, continua na tela e diz por que não envia. */
export function BotaoDeAcesso({ rotulo, enviando }: Props) {
  const { emAndamento } = useAcesso()
  const id = useId()
  const esperaVisita = emAndamento === 'visita'

  return (
    <>
      <div role="status">
        {esperaVisita && (
          <p id={id} className="campo-dica">
            Sua visita está sendo preparada. Para usar o formulário, cancele a visita.
          </p>
        )}
      </div>
      <button
        type="submit"
        className="botao botao-primario botao-largo"
        disabled={emAndamento === 'formulario'}
        aria-disabled={esperaVisita}
        aria-describedby={esperaVisita ? id : undefined}
      >
        {emAndamento === 'formulario' ? enviando : rotulo}
      </button>
    </>
  )
}
