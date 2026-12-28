import type { LinhaDaPrevia, SituacaoDaLinha } from '../../api/tipos'
import { formatarData } from '../../utils/datas'
import { formatarComSinal } from '../../utils/dinheiro'

const SITUACOES: Record<SituacaoDaLinha, string> = { NOVA: 'Nova', DUPLICADA: 'Duplicada', ERRO: 'Erro' }

interface Props {
  linhas: LinhaDaPrevia[]
  ignoradas: ReadonlySet<number>
  travada: boolean
  onMarcar: (numero: number, gravar: boolean) => void
}

/** Os papéis estão escritos pelo mesmo motivo da TabelaDeTransacoes: no celular o CSS a transforma em lista. */
export function TabelaDaPrevia({ linhas, ignoradas, travada, onMarcar }: Props) {
  return (
    <table role="table" className="tabela tabela-previa" aria-label="Linhas do arquivo">
      <thead role="rowgroup">
        <tr role="row">
          <th role="columnheader">Importar</th>
          <th role="columnheader">Linha</th>
          <th role="columnheader">Data</th>
          <th role="columnheader">Descrição</th>
          <th role="columnheader">Categoria</th>
          <th role="columnheader">Situação e motivo</th>
          <th role="columnheader" className="tabela-valor">
            Valor
          </th>
        </tr>
      </thead>
      <tbody role="rowgroup">
        {linhas.map((linha) => {
          const { numero, situacao, motivo, aviso, data, descricao, categoria, valorCentavos } = linha
          const nova = situacao === 'NOVA'
          const ignorada = nova && ignoradas.has(numero)
          return (
            <tr role="row" key={numero}>
              <td role="cell" className="previa-caixa">
                {nova && (
                  <label>
                    <input
                      type="checkbox"
                      aria-label={`Importar a linha ${numero}, ${descricao ?? 'sem descrição'}`}
                      aria-describedby={aviso ? `aviso-da-linha-${numero}` : undefined}
                      checked={!ignorada}
                      disabled={travada}
                      onChange={(evento) => onMarcar(numero, evento.target.checked)}
                    />
                  </label>
                )}
              </td>
              <td role="cell" className="previa-linha">
                <span className="previa-rotulo">Linha </span>
                {numero}
              </td>
              <td role="cell" className="tabela-data">
                {data ? <time dateTime={data}>{formatarData(data)}</time> : 'Sem data'}
              </td>
              <td role="cell" className="tabela-descricao">
                {descricao || 'Sem descrição'}
              </td>
              <td role="cell" className={`tabela-categoria ${categoria ? '' : 'sem-categoria'}`}>
                {categoria?.nome ?? (nova ? 'Sem categoria' : '')}
              </td>
              <td role="cell" className="previa-situacao">
                <span className={`selo selo-${situacao.toLowerCase()}`}>{SITUACOES[situacao]}</span>
                {aviso && (
                  <small id={`aviso-da-linha-${numero}`} className="previa-aviso">
                    {aviso}
                  </small>
                )}
                {(motivo || ignorada) && <small>{ignorada ? 'Desmarcada, não será importada' : motivo}</small>}
              </td>
              <td role="cell" className={`tabela-valor ${corDoValor(valorCentavos)}`}>
                {valorCentavos === null ? (
                  'Sem valor'
                ) : (
                  <>
                    <span className="valor">{formatarComSinal(valorCentavos)}</span>
                    <small>{valorCentavos < 0 ? 'Despesa' : 'Receita'}</small>
                  </>
                )}
              </td>
            </tr>
          )
        })}
      </tbody>
    </table>
  )
}

function corDoValor(centavos: number | null): string {
  if (centavos === null) return 'sem-categoria'
  return centavos < 0 ? 'despesa' : 'receita'
}
