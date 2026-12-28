import type { GastosPorCategoria } from '../../api/tipos'
import { useGastosPorCategoria } from '../../hooks/consultas'
import { formatarCentavos } from '../../utils/dinheiro'
import { nomeDoMes } from '../../utils/meses'
import { formatarPorcentagem, montarFatias } from '../../utils/relatorios'
import { EstadoDaConsulta } from '../EstadoDaConsulta'
import { AreaDoGrafico } from './AreaDoGrafico'
import { BlocoDoPainel } from './BlocoDoPainel'

export function GastosDoMes({ mes }: { mes: string }) {
  const consulta = useGastosPorCategoria(mes)
  return (
    <BlocoDoPainel titulo="Gastos por categoria" className="bloco-largo">
      <EstadoDaConsulta consulta={consulta}>
        {(gastos) =>
          gastos.categorias.length === 0 ? (
            <p className="bloco-vazio">Nenhum gasto em {nomeDoMes(mes)}.</p>
          ) : (
            <RoscaComLista gastos={gastos} />
          )
        }
      </EstadoDaConsulta>
    </BlocoDoPainel>
  )
}

function RoscaComLista({ gastos }: { gastos: GastosPorCategoria }) {
  const fatias = montarFatias(gastos.categorias)
  return (
    <div className="gastos">
      <div className="gastos-rosca">
        <AreaDoGrafico className="grafico-rosca">
          {({ GraficoDeGastos }) => <GraficoDeGastos fatias={fatias} />}
        </AreaDoGrafico>
        <p className="gastos-total">
          <span>Total gasto</span>
          <strong>{formatarCentavos(gastos.totalCentavos)}</strong>
        </p>
      </div>
      <ul className="valores">
        {fatias.map(({ chave, nome, cor, totalCentavos, mediaCentavos, porcentagem }) => (
          <li key={chave}>
            <span className="valores-cor" style={{ background: cor }} aria-hidden="true" />
            <span className="valores-nome">
              {nome}
              {/* Embaixo do nome: ao lado do valor, não caberia no celular. */}
              {mediaCentavos !== null && <small> média {formatarCentavos(mediaCentavos)}</small>}
            </span>
            <span className="valores-numeros">
              <strong>{formatarCentavos(totalCentavos)}</strong>
              <small>{formatarPorcentagem(porcentagem)}</small>
            </span>
          </li>
        ))}
      </ul>
    </div>
  )
}
