import { contar } from './textos'

/** Junta à mensagem o tempo do Retry-After, em segundos, arredondado para cima. */
export function quandoTentarDeNovo(mensagem: string, retryAfter: string | null): string {
  const segundos = /^\d+$/.test(retryAfter ?? '') ? Number(retryAfter) : 0
  // A mensagem pode já trazer o tempo; repeti-lo, talvez com outro arredondamento, confundiria.
  if (!segundos || /\d+ (segundo|minuto|hora)/.test(mensagem)) return mensagem

  const minutos = Math.ceil(segundos / 60)
  const tempo = minutos < 120 ? contar(minutos, 'minuto', 'minutos') : contar(Math.ceil(minutos / 60), 'hora', 'horas')
  return `${mensagem} Você pode tentar de novo em ${tempo}.`
}
