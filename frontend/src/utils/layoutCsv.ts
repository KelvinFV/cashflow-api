import type { LayoutCsv, SugestaoDeLayout } from '../api/tipos'

/** A API aceita colunas de 0 a 49. */
export const MAXIMO_DE_COLUNAS = 50

/** O que está nos controles. As escolhas dos dois jeitos de ler o valor ficam guardadas ao alternar entre eles. */
export interface RascunhoDeLayout extends SugestaoDeLayout {
  /** Débito e crédito em colunas separadas, em vez de uma coluna de valor. */
  duasColunas: boolean
}

export type CampoDeColuna = 'colunaData' | 'colunaDescricao' | 'colunaValor' | 'colunaDebito' | 'colunaCredito'

export const NOMES_DAS_COLUNAS: Record<CampoDeColuna, string> = {
  colunaData: 'Data',
  colunaDescricao: 'Descrição',
  colunaValor: 'Valor',
  colunaDebito: 'Débito',
  colunaCredito: 'Crédito',
}

const PEDIDOS: Record<CampoDeColuna, string> = {
  colunaData: 'Escolha a coluna da data.',
  colunaDescricao: 'Escolha a coluna da descrição.',
  colunaValor: 'Escolha a coluna do valor.',
  colunaDebito: 'Escolha a coluna do débito.',
  colunaCredito: 'Escolha a coluna do crédito.',
}


export function criarRascunho(layout: SugestaoDeLayout): RascunhoDeLayout {
  const { colunaValor, colunaDebito, colunaCredito } = layout
  return { ...layout, duasColunas: colunaValor === null && (colunaDebito !== null || colunaCredito !== null) }
}

/** Colunas que valem para o jeito escolhido de ler o valor. */
export function colunasEmUso({ duasColunas }: Pick<RascunhoDeLayout, 'duasColunas'>): CampoDeColuna[] {
  return duasColunas
    ? ['colunaData', 'colunaDescricao', 'colunaDebito', 'colunaCredito']
    : ['colunaData', 'colunaDescricao', 'colunaValor']
}

const COLUNAS_DO_RASCUNHO = [
  'colunaData',
  'colunaDescricao',
  'colunaValor',
  'colunaDebito',
  'colunaCredito',
  'duasColunas',
] as const
const VALORES_DO_RASCUNHO = ['decimal', 'inverterSinal'] as const

/** A pessoa ainda não mudou nada do que a análise sugeriu. */
export function layoutIntocado(atual: RascunhoDeLayout, sugestao: SugestaoDeLayout): boolean {
  const sugerido = criarRascunho(sugestao)
  return [...COLUNAS_DO_RASCUNHO, ...VALORES_DO_RASCUNHO].every((campo) => atual[campo] === sugerido[campo])
}

/**
 * Depois de reler o arquivo, a sugestão nova vale para o que a pessoa não mudou da anterior. Com outro
 * separador as colunas são outras, e as escolhas delas não valem mais. Sem `anterior`, tudo foi escolhido.
 */
export function refazerRascunho(
  atual: RascunhoDeLayout,
  anterior: SugestaoDeLayout | null,
  nova: SugestaoDeLayout,
): RascunhoDeLayout {
  const antes = anterior && criarRascunho(anterior)
  const mesmasColunas = atual.separador === nova.separador
  const mantidos = [...(mesmasColunas ? COLUNAS_DO_RASCUNHO : []), ...VALORES_DO_RASCUNHO].filter(
    (campo) => !antes || atual[campo] !== antes[campo],
  )
  return { ...criarRascunho(nova), ...Object.fromEntries(mantidos.map((campo) => [campo, atual[campo]])) }
}

/** Um número sem sinal de menos, parênteses nem letra de débito ou crédito. */
const NUMERO_POSITIVO = /^\+?\s*(?:R\$)?\s*\+?[\d.,\s]*[1-9][\d.,\s]*$/

/** Compras em fatura costumam vir positivas, ao contrário do extrato. */
export function maioriaPositiva(amostra: string[][], coluna: number): boolean {
  const valores = amostra.map((linha) => (linha[coluna] ?? '').trim()).filter(Boolean)
  return valores.filter((valor) => NUMERO_POSITIVO.test(valor)).length > valores.length / 2
}

export function montarLayout(rascunho: RascunhoDeLayout): SugestaoDeLayout {
  const { duasColunas, ...layout } = rascunho
  return duasColunas
    ? { ...layout, colunaValor: null, inverterSinal: false }
    : { ...layout, colunaDebito: null, colunaCredito: null }
}

export type Conferencia = { layout: LayoutCsv; erros?: undefined } | { layout?: undefined; erros: Record<string, string> }

/** Confere antes de enviar. As chaves dos erros são as mesmas da API, como "layout.colunaValor". */
export function conferirLayout(rascunho: RascunhoDeLayout, totalDeColunas: number): Conferencia {
  const erros: Record<string, string> = {}
  const usadas = new Map<number, CampoDeColuna>()
  for (const campo of colunasEmUso(rascunho)) {
    const coluna = rascunho[campo]
    if (coluna === null || coluna >= totalDeColunas) {
      erros[`layout.${campo}`] = PEDIDOS[campo]
      continue
    }
    const outra = usadas.get(coluna)
    if (outra) erros[`layout.${campo}`] = `Esta coluna já está em ${NOMES_DAS_COLUNAS[outra]}. Escolha outra.`
    else usadas.set(coluna, campo)
  }
  const { colunaData, colunaDescricao, ...resto } = montarLayout(rascunho)
  if (Object.keys(erros).length > 0 || colunaData === null || colunaDescricao === null) return { erros }
  return { layout: { ...resto, colunaData, colunaDescricao } }
}
