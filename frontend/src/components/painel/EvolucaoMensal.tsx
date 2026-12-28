import type { Movimento } from '../../api/tipos'
import { useEvolucao } from '../../hooks/consultas'
import { formatarCentavos, formatarSaldo } from '../../utils/dinheiro'
import { mesCurto, nomeDoMes } from '../../utils/meses'
import { semMovimento } from '../../utils/relatorios'
import { EstadoDaConsulta } from '../EstadoDaConsulta'
import { AreaDoGrafico } from './AreaDoGrafico'
import { BlocoDoPainel } from './BlocoDoPainel'

export function EvolucaoMensal({ mes }: { mes: string }) {
  const consulta = useEvolucao(mes)
  return (
    <BlocoDoPainel titulo="Receitas e despesas mês a mês" className="bloco-largo">
      <EstadoDaConsulta consulta={consulta}>
        {({ meses }) =>
          meses.every(semMovimento) ? (
            <p className="bloco-vazio">Nenhuma transação nos 12 meses até {nomeDoMes(mes)}.</p>
          ) : (
            <>
              <p className="bloco-periodo">
                De {nomeDoMes(meses[0]?.mes ?? mes)} a {nomeDoMes(mes)}
              </p>
              <ul className="legenda">
                <li className="legenda-receitas">Receitas</li>
                <li className="legenda-despesas">Despesas</li>
              </ul>
              <AreaDoGrafico className="grafico-barras">
                {({ GraficoDaEvolucao }) => <GraficoDaEvolucao meses={meses} />}
              </AreaDoGrafico>
              <details className="numeros">
                <summary>Ver os números em tabela</summary>
                <TabelaDaEvolucao meses={meses} />
              </details>
            </>
          )
        }
      </EstadoDaConsulta>
    </BlocoDoPainel>
  )
}

function TabelaDaEvolucao({ meses }: { meses: Movimento[] }) {
  return (
    // Recebe foco para rolar também pelo teclado.
    <div className="numeros-rolagem" role="region" aria-label="Receitas, despesas e saldo por mês" tabIndex={0}>
      <table>
        <thead>
          <tr>
            <th scope="col">Mês</th>
            <th scope="col">Receitas</th>
            <th scope="col">Despesas</th>
            <th scope="col">Saldo</th>
          </tr>
        </thead>
        <tbody>
          {meses.map(({ mes, receitasCentavos, despesasCentavos, saldoCentavos }) => (
            <tr key={mes}>
              <th scope="row">{mesCurto(mes)}</th>
              <td>{formatarCentavos(receitasCentavos)}</td>
              <td>{formatarCentavos(despesasCentavos)}</td>
              <td>{formatarSaldo(saldoCentavos)}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  )
}
