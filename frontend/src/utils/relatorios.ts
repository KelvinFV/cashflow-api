import type { GastoDaCategoria, Movimento, ResumoMensal } from '../api/tipos'
import { formatarNumero } from './textos'

type Comparacao = Pick<
  ResumoMensal,
  'despesasCentavos' | 'mediaDespesasCentavos' | 'mesesNaMedia' | 'variacaoPercentual'
>

/** "12% acima da média dos 3 meses anteriores" */
export function compararComMedia(resumo: Comparacao): string {
  const { despesasCentavos, mediaDespesasCentavos: media, mesesNaMedia, variacaoPercentual: variacao } = resumo
  if (media === null) return 'Ainda não há meses anteriores para comparar'
  const umMes = mesesNaMedia === 1
  if (variacao === null) {
    return umMes ? 'O mês anterior não teve despesas' : `Os ${mesesNaMedia} meses anteriores não tiveram despesas`
  }
  if (variacao === 0) {
    const quase = despesasCentavos === media ? 'Igual' : 'Quase igual'
    return umMes ? `${quase} ao mês anterior` : `${quase} à média dos ${mesesNaMedia} meses anteriores`
  }
  const distancia = `${formatarNumero(Math.abs(variacao))}% ${variacao > 0 ? 'acima' : 'abaixo'}`
  return umMes ? `${distancia} do mês anterior` : `${distancia} da média dos ${mesesNaMedia} meses anteriores`
}

export function semMovimento({ receitasCentavos, despesasCentavos }: Omit<Movimento, 'mes'>): boolean {
  return receitasCentavos === 0 && despesasCentavos === 0
}

/**
 * Porcentagens inteiras que somam exatamente 100: arredonda tudo para baixo e dá os pontos que faltam a quem
 * perdeu mais no arredondamento.
 */
export function distribuirPorcentagens(valores: readonly number[]): number[] {
  const total = valores.reduce((soma, valor) => soma + valor, 0)
  if (total <= 0) return valores.map(() => 0)
  const exatas = valores.map((valor) => (valor / total) * 100)
  const inteiras = exatas.map(Math.floor)
  const faltam = 100 - inteiras.reduce((soma, valor) => soma + valor, 0)
  const porPerda = exatas.map((exata, i) => ({ i, perda: exata % 1 })).sort((a, b) => b.perda - a.perda || a.i - b.i)
  for (const { i } of porPerda.slice(0, faltam)) inteiras[i] = (inteiras[i] ?? 0) + 1
  return inteiras
}

/** Uma categoria com gasto nunca aparece como 0%. */
export function formatarPorcentagem(porcentagem: number): string {
  return porcentagem === 0 ? 'menos de 1%' : `${porcentagem}%`
}

export interface Fatia {
  chave: string
  nome: string
  totalCentavos: number
  /** Nula sem meses anteriores para comparar. */
  mediaCentavos: number | null
  porcentagem: number
  cor: string
}

/** Se faltar a de uma categoria, a soma seria menor que a média de verdade. */
function somarMedias(gastos: readonly GastoDaCategoria[]): number | null {
  return gastos.reduce<number | null>(
    (soma, { mediaCentavos }) => (soma === null || mediaCentavos === null ? null : soma + mediaCentavos),
    0,
  )
}

const CORES = [1, 2, 3, 4, 5, 6, 7].map((n) => `var(--grafico-${n})`)
const COR_DAS_OUTRAS = 'var(--grafico-outras)'

/**
 * Fatias do gráfico e da lista, com a cor pela posição. O que não tem cor própria vira "Outras categorias", que
 * sempre junta pelo menos duas e não se confunde com a categoria "Outros".
 */
export function montarFatias(gastos: readonly GastoDaCategoria[]): Fatia[] {
  const cabemTodas = gastos.length <= CORES.length
  const maiores = cabemTodas ? gastos : gastos.slice(0, CORES.length - 1)
  const resto = gastos.slice(maiores.length)

  const fatias = maiores.map(({ categoria, totalCentavos, mediaCentavos }, i) => ({
    chave: String(categoria?.id ?? 'sem'),
    nome: categoria?.nome ?? 'Sem categoria',
    totalCentavos,
    mediaCentavos,
    cor: CORES[i] ?? COR_DAS_OUTRAS,
  }))
  if (resto.length > 0) {
    fatias.push({
      chave: 'outras',
      nome: `Outras categorias (${resto.length})`,
      totalCentavos: resto.reduce((soma, { totalCentavos }) => soma + totalCentavos, 0),
      mediaCentavos: somarMedias(resto),
      cor: COR_DAS_OUTRAS,
    })
  }
  const porcentagens = distribuirPorcentagens(fatias.map(({ totalCentavos }) => totalCentavos))
  return fatias.map((fatia, i) => ({ ...fatia, porcentagem: porcentagens[i] ?? 0 }))
}
