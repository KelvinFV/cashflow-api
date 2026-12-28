import type { ReactNode } from 'react'
import { formatarComSinal } from '../utils/dinheiro'
import { EntradaDeVisitante } from './EntradaDeVisitante'
import { Marca } from './Marca'

/** Lançamentos inventados, só para ilustrar. */
const EXEMPLO = [
  { descricao: 'Salário', centavos: 420000 },
  { descricao: 'Mercado da Praça', centavos: -18640 },
  { descricao: 'Passagem de ônibus', centavos: -1050 },
  { descricao: 'Cinema', centavos: -3200 },
]

interface Props {
  titulo: string
  aviso?: ReactNode
  children: ReactNode
}

export function MolduraDeAcesso({ titulo, aviso, children }: Props) {
  return (
    <div className="acesso">
      <title>{`${titulo} | CashFlow`}</title>
      <div className="acesso-capa">
        <Marca />
        <p className="acesso-frase">Cada real que entra e sai, no lugar certo.</p>
        <ul className="acesso-exemplo" aria-hidden="true">
          {EXEMPLO.map(({ descricao, centavos }) => (
            <li key={descricao}>
              <span>{descricao}</span>
              <span>{formatarComSinal(centavos)}</span>
            </li>
          ))}
        </ul>
      </div>
      <main className="acesso-formulario">
        <h1>{titulo}</h1>
        {aviso}
        <EntradaDeVisitante />
        {children}
      </main>
    </div>
  )
}
