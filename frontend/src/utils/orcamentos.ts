import type { Categoria, Orcamento, SituacaoDoOrcamento } from '../api/tipos'
import { formatarCentavos } from './dinheiro'
import { nomeDoMes } from './meses'
import { contar } from './textos'

/** A API chama de estourado também o gasto igual ao limite, que ainda não passou dele. */
export type SituacaoNaTela = SituacaoDoOrcamento | 'NO_LIMITE'

export const SITUACOES_DO_ORCAMENTO: Record<SituacaoNaTela, string> = {
  OK: 'OK',
  ATENCAO: 'Atenção',
  NO_LIMITE: 'No limite',
  ESTOURADO: 'Estourado',
}

export function situacaoNaTela({ situacao, gastoCentavos, limiteCentavos }: Orcamento): SituacaoNaTela {
  return gastoCentavos === limiteCentavos ? 'NO_LIMITE' : situacao
}

export function textoDoRestante({ limiteCentavos, gastoCentavos }: Orcamento): string {
  const restante = limiteCentavos - gastoCentavos
  if (restante === 0) return 'Chegou ao limite'
  return restante > 0 ? `Resta ${formatarCentavos(restante)}` : `Passou ${formatarCentavos(-restante)}`
}

/** Só pode haver um orçamento por categoria no mês. */
export function categoriasSemOrcamento(categorias: Categoria[], orcamentos: readonly Orcamento[]): Categoria[] {
  const usadas = new Set(orcamentos.map(({ categoria }) => categoria.id))
  return categorias.filter(({ id }) => !usadas.has(id))
}

/** Os que mais precisam de atenção primeiro. */
export function maisApertados(orcamentos: readonly Orcamento[], quantidade: number): Orcamento[] {
  return [...orcamentos].sort((a, b) => b.percentual - a.percentual).slice(0, quantidade)
}

export function resumirCopia(copiados: number, origem: string): string {
  if (copiados === 0) return `Nada para copiar: ${nomeDoMes(origem)} não tem orçamento que falte neste mês.`
  return `${contar(copiados, 'orçamento copiado', 'orçamentos copiados')} de ${nomeDoMes(origem)}.`
}
