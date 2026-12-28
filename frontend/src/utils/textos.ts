import type { Reaplicacao, TipoConta } from '../api/tipos'

export const TIPOS_DE_CONTA: Record<TipoConta, string> = {
  CORRENTE: 'Conta corrente',
  CARTAO: 'Cartão de crédito',
  CARTEIRA: 'Carteira',
}

const NUMERO = new Intl.NumberFormat('pt-BR')

export function formatarNumero(numero: number): string {
  return NUMERO.format(numero)
}

export function contar(quantidade: number, singular: string, plural: string): string {
  return `${formatarNumero(quantidade)} ${quantidade === 1 ? singular : plural}`
}

export function resumirReaplicacao({ analisadas, alteradas }: Reaplicacao): string {
  const vistas = contar(analisadas, 'transação analisada', 'transações analisadas')
  return `${vistas}, ${contar(alteradas, 'alterada', 'alteradas')}.`
}

/** Corta sem deixar meio emoji no fim, que a API recusaria. */
export function limitar(texto: string, maximo: number): string {
  return texto.slice(0, maximo).replace(/[\uD800-\uDBFF]$/, '')
}
