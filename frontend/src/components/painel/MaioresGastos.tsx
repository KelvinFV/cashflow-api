import { useMaioresEstabelecimentos } from '../../hooks/consultas'
import { formatarCentavos } from '../../utils/dinheiro'
import { nomeDoMes } from '../../utils/meses'
import { contar } from '../../utils/textos'
import { EstadoDaConsulta } from '../EstadoDaConsulta'
import { BlocoDoPainel } from './BlocoDoPainel'

export function MaioresGastos({ mes }: { mes: string }) {
  const consulta = useMaioresEstabelecimentos(mes)
  return (
    <BlocoDoPainel titulo="Onde você mais gastou">
      <EstadoDaConsulta consulta={consulta}>
        {({ estabelecimentos }) =>
          estabelecimentos.length === 0 ? (
            <p className="bloco-vazio">Nenhum gasto em {nomeDoMes(mes)}.</p>
          ) : (
            <ol className="valores">
              {estabelecimentos.map(({ descricao, totalCentavos, quantidade }) => (
                <li key={descricao}>
                  <span className="valores-nome">{descricao}</span>
                  <span className="valores-numeros">
                    <strong>{formatarCentavos(totalCentavos)}</strong>
                    <small>{contar(quantidade, 'transação', 'transações')}</small>
                  </span>
                </li>
              ))}
            </ol>
          )
        }
      </EstadoDaConsulta>
    </BlocoDoPainel>
  )
}
