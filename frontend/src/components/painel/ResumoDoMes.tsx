import type { ResumoMensal } from '../../api/tipos'
import { useResumo } from '../../hooks/consultas'
import { formatarCentavos, formatarSaldo } from '../../utils/dinheiro'
import { mesAtual, nomeDoMes } from '../../utils/meses'
import { compararComMedia, semMovimento } from '../../utils/relatorios'
import { EstadoDaConsulta } from '../EstadoDaConsulta'

export function ResumoDoMes({ mes }: { mes: string }) {
  const consulta = useResumo(mes)
  return (
    <section aria-label="Resumo do mês">
      <EstadoDaConsulta consulta={consulta}>{(resumo) => <Numeros resumo={resumo} mes={mes} />}</EstadoDaConsulta>
    </section>
  )
}

function Numeros({ resumo, mes }: { resumo: ResumoMensal; mes: string }) {
  const { receitasCentavos, despesasCentavos, saldoCentavos, mediaDespesasCentavos, variacaoPercentual } = resumo
  const vazio = semMovimento(resumo)
  // Um mês pela metade quase sempre fica abaixo da média.
  const incompleto = variacaoPercentual !== null && mes >= mesAtual()

  return (
    <>
      {vazio && (
        <p className="mensagem mensagem-aviso resumo-aviso">
          Nenhuma transação em {nomeDoMes(mes)}. Use as setas para ver outro mês.
        </p>
      )}
      <dl className="resumo">
        <div>
          <dt>Receitas</dt>
          <dd className="resumo-valor receita">{formatarCentavos(receitasCentavos)}</dd>
        </div>
        <div>
          <dt>Despesas</dt>
          <dd className="resumo-valor despesa">{formatarCentavos(despesasCentavos)}</dd>
          {/* Comparar um mês sem nada diria "100% abaixo da média", o que não informa. */}
          {!vazio && (
            <dd className="resumo-detalhe">
              {compararComMedia(resumo)}
              {mediaDespesasCentavos ? ` (${formatarCentavos(mediaDespesasCentavos)})` : ''}
              {incompleto && '. O mês ainda não terminou.'}
            </dd>
          )}
        </div>
        <div>
          <dt>Saldo</dt>
          <dd className="resumo-valor">{formatarSaldo(saldoCentavos)}</dd>
          {!vazio && (
            <dd className="resumo-detalhe">
              {saldoCentavos < 0 ? 'Saiu mais do que entrou' : saldoCentavos > 0 ? 'Entrou mais do que saiu' : 'Entrou o mesmo que saiu'}
            </dd>
          )}
        </div>
      </dl>
    </>
  )
}
