/** Datas da API são texto yyyy-MM-dd. new Date('2026-01-10') seria UTC e viraria dia 9 no Brasil. */

export function formatarData(data: string): string {
  return data.split('-').reverse().join('/')
}

export function hojeLocal(agora = new Date()): string {
  const ano = String(agora.getFullYear()).padStart(4, '0')
  const mes = String(agora.getMonth() + 1).padStart(2, '0')
  const dia = String(agora.getDate()).padStart(2, '0')
  return `${ano}-${mes}-${dia}`
}

/** Mesma faixa da API. */
export const DATA_MINIMA = '1900-01-01'
export const DATA_MAXIMA = '2999-12-31'
export const FORA_DA_FAIXA = 'Use uma data entre 01/01/1900 e 31/12/2999.'

/** Texto yyyy-MM-dd pode ser comparado em ordem alfabética. */
export function foraDaFaixa(data: string): boolean {
  return data !== '' && (data < DATA_MINIMA || data > DATA_MAXIMA || data.length !== 10)
}

export interface ErrosDoPeriodo {
  de?: string
  ate?: string
}

export function validarPeriodo(de: string, ate: string): ErrosDoPeriodo {
  const erros: ErrosDoPeriodo = {}
  if (foraDaFaixa(de)) erros.de = FORA_DA_FAIXA
  if (foraDaFaixa(ate)) erros.ate = FORA_DA_FAIXA
  if (!erros.de && !erros.ate && de && ate && de > ate) erros.de = 'A data inicial não pode ser depois da final.'
  return erros
}
