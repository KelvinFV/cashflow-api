import type { ReactNode } from 'react'

/** O título recebe o foco quando o passo aparece. */
export function TituloDoPasso({ titulo, children }: { titulo: string; children?: ReactNode }) {
  return (
    <div className="passo-titulo">
      <h2 id="titulo-do-passo" tabIndex={-1}>
        {titulo}
      </h2>
      {children && <p>{children}</p>}
    </div>
  )
}
