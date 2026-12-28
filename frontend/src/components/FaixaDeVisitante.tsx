import { Link } from 'react-router'

export function FaixaDeVisitante() {
  return (
    <aside className="faixa-visita" aria-label="Sobre esta visita">
      <p>
        Estes dados são fictícios e somem quando você sai ou depois de um tempo. Não importe um extrato real.{' '}
        <Link to="/cadastro">Criar meu cadastro</Link>
      </p>
    </aside>
  )
}
