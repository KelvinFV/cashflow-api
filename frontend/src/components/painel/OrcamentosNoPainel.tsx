import { Link } from 'react-router'
import { useOrcamentos } from '../../hooks/consultas'
import { nomeDoMes } from '../../utils/meses'
import { maisApertados } from '../../utils/orcamentos'
import { EstadoDaConsulta } from '../EstadoDaConsulta'
import { ProgressoDoOrcamento } from '../ProgressoDoOrcamento'
import { BlocoDoPainel } from './BlocoDoPainel'

const NO_PAINEL = 5

export function OrcamentosNoPainel({ mes }: { mes: string }) {
  const consulta = useOrcamentos(mes)
  const destino = `/orcamentos?mes=${mes}`

  return (
    <BlocoDoPainel titulo="Orçamentos do mês">
      <EstadoDaConsulta consulta={consulta}>
        {(lista) =>
          lista.length === 0 ? (
            <div className="bloco-vazio">
              <p>Nenhum orçamento em {nomeDoMes(mes)}.</p>
              <Link to={destino}>Criar um orçamento</Link>
            </div>
          ) : (
            <>
              <ul className="orcamentos-do-painel">
                {maisApertados(lista, NO_PAINEL).map((orcamento) => (
                  <li key={orcamento.id}>
                    <ProgressoDoOrcamento orcamento={orcamento} />
                  </li>
                ))}
              </ul>
              <Link to={destino}>
                {lista.length > NO_PAINEL ? `Ver todos os ${lista.length} orçamentos` : 'Ver orçamentos'}
              </Link>
            </>
          )
        }
      </EstadoDaConsulta>
    </BlocoDoPainel>
  )
}
