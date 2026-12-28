import { Link, type LinkProps } from 'react-router'
import { useAcesso } from '../hooks/useAcesso'

/** Link das telas de acesso. Com o login ou o cadastro em andamento não sai da tela, para a resposta não se perder. */
export function LinkDeAcesso(props: LinkProps) {
  const bloqueado = useAcesso().emAndamento === 'formulario'
  return (
    <Link
      {...props}
      aria-disabled={bloqueado || undefined}
      onClick={(evento) => {
        if (bloqueado) evento.preventDefault()
      }}
    />
  )
}
