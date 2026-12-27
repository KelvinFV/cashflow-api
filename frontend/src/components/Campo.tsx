import { useId, type ReactNode } from 'react'

interface Atributos {
  id: string
  'aria-invalid': boolean
  'aria-describedby': string | undefined
}

interface Props {
  rotulo: string
  erro?: string
  dica?: string
  className?: string
  children: (atributos: Atributos) => ReactNode
}

/** Liga o rótulo, a dica e o erro ao controle, que recebe os atributos prontos. */
export function Campo({ rotulo, erro, dica, className = '', children }: Props) {
  const id = useId()
  const descricoes = [dica && `${id}-dica`, erro && `${id}-erro`].filter(Boolean).join(' ')

  return (
    <div className={`campo ${className}`}>
      <label htmlFor={id}>{rotulo}</label>
      {children({ id, 'aria-invalid': Boolean(erro), 'aria-describedby': descricoes || undefined })}
      {dica && (
        <p id={`${id}-dica`} className="campo-dica">
          {dica}
        </p>
      )}
      {erro && (
        <p id={`${id}-erro`} className="campo-erro">
          {erro}
        </p>
      )}
    </div>
  )
}
