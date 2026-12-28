import type { ReactNode } from 'react'

export type Tom = 'normal' | 'bom' | 'atencao' | 'ruim'

interface Props {
  nome: string
  situacao: string
  tom: Tom
  percentual: number
  /** O que já foi, "R$ 320,00 de R$ 500,00". */
  andamento: string
  /** O que resta, falta ou passou. */
  diferenca: string
  children?: ReactNode
}

/** Orçamento ou meta com a barra. Ela só repete o que o texto já diz, por isso o leitor de tela a ignora. */
export function Progresso({ nome, situacao, tom, percentual, andamento, diferenca, children }: Props) {
  return (
    <div className={`progresso progresso-${tom}`}>
      <div className="progresso-topo">
        <strong>{nome}</strong>
        <span className="situacao">{situacao}</span>
      </div>
      <div className="progresso-barra" aria-hidden="true">
        <span style={{ width: `${Math.min(percentual, 100)}%` }} />
      </div>
      <div className="progresso-numeros">
        <span>
          {andamento} ({percentual}%)
        </span>
        <span className="progresso-diferenca">{diferenca}</span>
      </div>
      {children}
    </div>
  )
}
