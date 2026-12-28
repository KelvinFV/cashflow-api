import { expect, it } from 'vitest'
import { quandoTentarDeNovo } from './espera'

it.each([
  ['1', '1 minuto'],
  ['60', '1 minuto'],
  ['61', '2 minutos'],
  ['3600', '60 minutos'],
  ['7200', '2 horas'],
  ['7201', '3 horas'],
])('diz o tempo de %s segundos como %s', (segundos, tempo) => {
  expect(quandoTentarDeNovo('Muitas tentativas.', segundos)).toBe(
    `Muitas tentativas. Você pode tentar de novo em ${tempo}.`,
  )
})

it.each([null, '', '0', '-5', '1.5', 'Mon, 28 Dec 2026 10:00:00 GMT'])('deixa a mensagem como veio com %j', (valor) => {
  expect(quandoTentarDeNovo('Muitas tentativas.', valor)).toBe('Muitas tentativas.')
})

it('não repete o tempo que a mensagem já traz', () => {
  expect(quandoTentarDeNovo('Tente de novo em 5 minutos.', '250')).toBe('Tente de novo em 5 minutos.')
})
