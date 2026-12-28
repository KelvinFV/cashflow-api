import { hojeLocal } from './datas'

/** Mês da API é texto aaaa-mm e pode ser comparado em ordem alfabética. Nunca passa por Date, por causa do fuso. */
const MES_MINIMO = '1900-01'
const MES_MAXIMO = '2999-12'

export const NOMES_DOS_MESES = [
  'janeiro',
  'fevereiro',
  'março',
  'abril',
  'maio',
  'junho',
  'julho',
  'agosto',
  'setembro',
  'outubro',
  'novembro',
  'dezembro',
]

export function mesAtual(agora = new Date()): string {
  return hojeLocal(agora).slice(0, 7)
}

export function ehMes(texto: string | null): texto is string {
  return texto !== null && /^\d{4}-(0[1-9]|1[0-2])$/.test(texto) && texto >= MES_MINIMO && texto <= MES_MAXIMO
}

/** `mes` de 1 a 12. */
export function montarMes(ano: number, mes: number): string {
  return `${String(ano).padStart(4, '0')}-${String(mes).padStart(2, '0')}`
}

export function partesDoMes(texto: string): { ano: number; mes: number } {
  return { ano: Number(texto.slice(0, 4)), mes: Number(texto.slice(5, 7)) }
}

/** Nulo quando o resultado sai da faixa que a API aceita. */
export function somarMeses(texto: string, quantidade: number): string | null {
  const { ano, mes } = partesDoMes(texto)
  const total = ano * 12 + (mes - 1) + quantidade
  const resultado = montarMes(Math.floor(total / 12), (total % 12) + 1)
  return ehMes(resultado) ? resultado : null
}

/** "dezembro de 2026" */
export function nomeDoMes(texto: string): string {
  const { ano, mes } = partesDoMes(texto)
  return `${NOMES_DOS_MESES[mes - 1]} de ${ano}`
}

/** "dez/26" */
export function mesCurto(texto: string): string {
  return `${NOMES_DOS_MESES[partesDoMes(texto).mes - 1]?.slice(0, 3)}/${texto.slice(2, 4)}`
}

/** Anos do seletor: dez para trás e cinco para a frente, contados do ano atual e do que está na tela. */
export function anosDoSeletor(texto: string, atual = mesAtual()): number[] {
  const anos = [partesDoMes(texto).ano, partesDoMes(atual).ano]
  const primeiro = Math.max(partesDoMes(MES_MINIMO).ano, Math.min(...anos) - 10)
  const ultimo = Math.min(partesDoMes(MES_MAXIMO).ano, Math.max(...anos) + 5)
  // Um endereço com o ano 2999 não pode encher o seletor com mil opções.
  if (ultimo - primeiro > 100) return anosDoSeletor(texto, texto)
  return Array.from({ length: ultimo - primeiro + 1 }, (_, i) => primeiro + i)
}
