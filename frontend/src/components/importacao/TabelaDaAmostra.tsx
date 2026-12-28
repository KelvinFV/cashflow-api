import { colunasEmUso, NOMES_DAS_COLUNAS, type RascunhoDeLayout } from '../../utils/layoutCsv'
import type { AnaliseCsv } from '../../api/tipos'
import { limitar } from '../../utils/textos'

/** Um separador errado pode juntar o arquivo inteiro em uma célula. */
const MAXIMO_POR_CELULA = 80

interface Props {
  analise: AnaliseCsv
  rascunho: RascunhoDeLayout
  relendo: boolean
}

export function TabelaDaAmostra({ analise: { colunas, amostra }, rascunho, relendo }: Props) {
  const usos = new Map(colunasEmUso(rascunho).map((campo) => [rascunho[campo], NOMES_DAS_COLUNAS[campo]]))

  return (
    // Recebe foco para rolar também pelo teclado.
    <div
      id="comeco-do-arquivo"
      className="amostra"
      role="region"
      aria-label="Começo do arquivo"
      aria-busy={relendo}
      tabIndex={0}
    >
      <table>
        <thead>
          <tr>
            {colunas.map((nome, i) => (
              <th key={i} scope="col" className={usos.has(i) ? 'amostra-usada' : undefined}>
                {limitar(nome, MAXIMO_POR_CELULA)}
                {usos.has(i) && <small>Usada como {usos.get(i)}</small>}
              </th>
            ))}
          </tr>
        </thead>
        <tbody>
          {amostra.map((linha, i) => (
            <tr key={i}>
              {colunas.map((_, j) => (
                <td key={j}>{limitar(linha[j] ?? '', MAXIMO_POR_CELULA)}</td>
              ))}
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  )
}
