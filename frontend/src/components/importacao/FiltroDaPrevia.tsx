import type { PreviaDaImportacao } from '../../api/tipos'
import { linhasComAviso, type FiltroDaPrevia as Filtro } from '../../utils/previa'
import { formatarNumero } from '../../utils/textos'

interface Props {
  previa: PreviaDaImportacao
  atual: Filtro
  onMudar: (filtro: Filtro) => void
}

/** As contagens são também o filtro da lista. */
export function FiltroDaPrevia({ previa, atual, onMudar }: Props) {
  const avisos = linhasComAviso(previa).length
  const opcoes: { filtro: Filtro; nome: string; total: number }[] = [
    { filtro: 'TODAS', nome: 'Todas', total: previa.linhas.length },
    { filtro: 'NOVA', nome: 'Novas', total: previa.novas },
    { filtro: 'DUPLICADA', nome: 'Duplicadas', total: previa.duplicadas },
    { filtro: 'ERRO', nome: 'Com erro', total: previa.erros },
    ...(avisos > 0 ? [{ filtro: 'AVISO' as const, nome: 'Com aviso', total: avisos }] : []),
  ]
  return (
    <div className="contagens" role="group" aria-label="Mostrar">
      {opcoes.map(({ filtro, nome, total }) => (
        <button key={filtro} type="button" aria-pressed={filtro === atual} onClick={() => onMudar(filtro)}>
          <strong>{formatarNumero(total)}</strong> {nome}
        </button>
      ))}
    </div>
  )
}
