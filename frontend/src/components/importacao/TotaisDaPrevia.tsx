import type { PreviaDaImportacao } from '../../api/tipos'
import { formatarCentavos, formatarComSinal } from '../../utils/dinheiro'
import { somarMarcadas } from '../../utils/previa'

interface Props {
  previa: PreviaDaImportacao
  ignoradas: ReadonlySet<number>
}

/** Somas do arquivo inteiro: denunciam o sinal trocado ou o saldo no lugar do valor. */
export function TotaisDaPrevia({ previa, ignoradas }: Props) {
  const { entradas, saidas } = somarMarcadas(previa, ignoradas)
  return (
    <dl className="totais">
      <div>
        <dt>Entradas</dt>
        <dd className="receita">{formatar(entradas)}</dd>
      </div>
      <div>
        <dt>Saídas</dt>
        <dd className="despesa">{formatar(saidas)}</dd>
      </div>
    </dl>
  )
}

/** Zero não tem sinal. */
function formatar(centavos: number): string {
  return centavos === 0 ? formatarCentavos(0) : formatarComSinal(centavos)
}
