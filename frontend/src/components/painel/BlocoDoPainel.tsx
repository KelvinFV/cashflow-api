import { useId, type ReactNode } from 'react'

interface Props {
  titulo: string
  className?: string
  children: ReactNode
}

export function BlocoDoPainel({ titulo, className = '', children }: Props) {
  const id = useId()
  return (
    <section aria-labelledby={id} className={`bloco ${className}`}>
      <h2 id={id}>{titulo}</h2>
      {children}
    </section>
  )
}
