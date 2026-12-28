import type { LinhaDaPrevia, PreviaDaImportacao, ResultadoDaImportacao, SituacaoDaLinha } from '../api/tipos'
import { contar } from './textos'

export function linhasNovas(previa: PreviaDaImportacao): LinhaDaPrevia[] {
  return previa.linhas.filter(({ situacao }) => situacao === 'NOVA')
}

export function linhasComAviso(previa: PreviaDaImportacao): LinhaDaPrevia[] {
  return linhasNovas(previa).filter(({ aviso }) => aviso)
}

export function linhasMarcadas(previa: PreviaDaImportacao, ignoradas: ReadonlySet<number>): LinhaDaPrevia[] {
  return linhasNovas(previa).filter(({ numero }) => !ignoradas.has(numero))
}

/**
 * Linhas que começam desmarcadas. As com aviso esperam a decisão da pessoa; ao refazer a prévia, vale o que
 * ela já tinha visto e escolhido.
 */
export function ignoradasDaPrevia(
  nova: PreviaDaImportacao,
  anterior: PreviaDaImportacao | null,
  ignoradas: ReadonlySet<number>,
): Set<number> {
  const antes = new Map((anterior ? linhasNovas(anterior) : []).map((linha) => [linha.numero, linha]))
  const desmarcadas = linhasNovas(nova).filter(({ numero, aviso }) => {
    const vista = antes.get(numero)
    const jaDecidida = vista && (vista.aviso || !aviso)
    return jaDecidida ? ignoradas.has(numero) : Boolean(aviso)
  })
  return new Set(desmarcadas.map(({ numero }) => numero))
}

/**
 * O que a gravação não deve levar: as desmarcadas e as duplicadas, que podem ter sido apagadas em outra aba
 * e entrariam sem a pessoa ter escolhido.
 */
export function numerosAIgnorar(previa: PreviaDaImportacao, ignoradas: ReadonlySet<number>): number[] {
  return previa.linhas
    .filter(({ situacao, numero }) => situacao === 'DUPLICADA' || (situacao === 'NOVA' && ignoradas.has(numero)))
    .map(({ numero }) => numero)
}

/** Somas em centavos inteiros. As saídas vêm negativas, como na lista. */
export function somarMarcadas(previa: PreviaDaImportacao, ignoradas: ReadonlySet<number>) {
  let entradas = 0
  let saidas = 0
  for (const { valorCentavos } of linhasMarcadas(previa, ignoradas)) {
    if (valorCentavos === null) continue
    if (valorCentavos < 0) saidas += valorCentavos
    else entradas += valorCentavos
  }
  return { entradas, saidas }
}

export type FiltroDaPrevia = SituacaoDaLinha | 'TODAS' | 'AVISO'

export function filtrarLinhas(previa: PreviaDaImportacao, filtro: FiltroDaPrevia): LinhaDaPrevia[] {
  if (filtro === 'TODAS') return previa.linhas
  if (filtro === 'AVISO') return linhasComAviso(previa)
  return previa.linhas.filter(({ situacao }) => situacao === filtro)
}

export function resumirPrevia(previa: PreviaDaImportacao): string {
  const { novas, duplicadas, erros } = previa
  const avisos = linhasComAviso(previa).length
  return [
    contar(novas, 'transação nova', 'transações novas'),
    contar(duplicadas, 'duplicada', 'duplicadas'),
    `${contar(erros, 'linha', 'linhas')} com erro`,
    ...(avisos > 0 ? [`${contar(avisos, 'linha', 'linhas')} com aviso`] : []),
  ].join(', ')
}

/** Entre a prévia e a gravação, outra aba ou aparelho pode ter importado ou apagado transações. */
export function explicarDiferenca(
  { gravadas, duplicadas, ignoradas }: ResultadoDaImportacao,
  previa: PreviaDaImportacao,
  esperadas: number,
): string | undefined {
  // A API conta como ignoradas só as que gravaria: além das desmarcadas, são duplicadas que deixaram de ser.
  const liberadas = ignoradas - (previa.novas - esperadas)
  const sobreLiberadas =
    liberadas > 0 && liberadas <= previa.duplicadas
      ? `${contar(liberadas, 'linha que a prévia mostrava como duplicada já não está no CashFlow e ficou', 'linhas que a prévia mostrava como duplicadas já não estão no CashFlow e ficaram')} de fora. Se quiser trazer de volta, importe o arquivo de novo.`
      : undefined
  const partes = [compararTotais(gravadas, duplicadas, previa, esperadas), sobreLiberadas]
  return partes.filter(Boolean).join(' ') || undefined
}

function compararTotais(gravadas: number, duplicadas: number, previa: PreviaDaImportacao, esperadas: number) {
  if (gravadas === esperadas) return undefined
  const comparacao = `Você ia gravar ${contar(esperadas, 'transação', 'transações')}, mas ${gravadas === 0 ? 'nenhuma foi gravada' : contar(gravadas, 'foi gravada', 'foram gravadas')}.`
  if (gravadas > esperadas) {
    return `${comparacao} Linhas que a prévia mostrava com erro passaram a valer na hora de gravar. Confira a lista de transações.`
  }
  return duplicadas > previa.duplicadas
    ? `${comparacao} As outras entraram no CashFlow depois da prévia, por outra aba ou aparelho, e não foram repetidas.`
    : `${comparacao} Algo mudou no CashFlow depois da prévia. Confira a lista de transações.`
}
