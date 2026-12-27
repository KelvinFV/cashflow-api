import type { ReactNode } from 'react'

interface Props {
  titulo: string
  descricao: string
  children?: ReactNode
}

export function CabecalhoDaPagina({ titulo, descricao, children }: Props) {
  return (
    <header className="cabecalho">
      <title>{`${titulo} | CashFlow`}</title>
      <div>
        <h1 id="titulo-da-pagina" tabIndex={-1}>
          {titulo}
        </h1>
        <p>{descricao}</p>
      </div>
      {children && <div className="cabecalho-acoes">{children}</div>}
    </header>
  )
}
