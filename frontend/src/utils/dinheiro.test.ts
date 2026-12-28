import { describe, expect, it } from 'vitest'
import { abreviarCentavos, formatarComSinal, formatarSaldo, lerCentavos, valorParaCampo } from './dinheiro'

it.each([
  [-15_050, '−R$ 150,50'],
  [0, 'R$ 0,00'],
  [15_050, '+R$ 150,50'],
])('o saldo de %i centavos aparece como "%s"', (centavos, texto) => {
  expect(formatarSaldo(centavos).replaceAll('\u00a0', ' ')).toBe(texto)
})

describe('lerCentavos', () => {
  it.each([
    ['25,90', 2590],
    ['25,9', 2590],
    ['25', 2500],
    ['1.234,56', 123456],
    ['1234,56', 123456],
    ['1.234', 123400],
    ['R$ 0,07', 7],
    [' 1,15 ', 115],
    ['10.000.000.000,00', 1_000_000_000_000],
  ])('lê %s', (texto, centavos) => {
    expect(lerCentavos(texto)).toEqual({ centavos })
  })

  it.each(['', '0', '0,00', '-5', '25.90', '1.23,00', '1,234.56', '1,999', 'abc', '10.000.000.000,01', '9'.repeat(40)])(
    'recusa "%s"',
    (texto) => {
      expect(lerCentavos(texto).erro).toBeTruthy()
    },
  )
})

it('formata com sinal', () => {
  expect(formatarComSinal(-123456).replace(/\s/g, ' ')).toBe('−R$ 1.234,56')
  expect(formatarComSinal(7).replace(/\s/g, ' ')).toBe('+R$ 0,07')
})

it('aceita zero e recusa sinal sem falar em despesa quando o formulário pede', () => {
  expect(lerCentavos('0', { aceitaZero: true })).toEqual({ centavos: 0 })
  expect(lerCentavos('-1', { semTipo: true })).toEqual({ erro: 'Digite o valor sem sinal.' })
})

it.each([0, 5, 90, 123_456, 1_000_000_000_000])('devolve %i centavos ao campo sem perder nada', (centavos) => {
  expect(lerCentavos(valorParaCampo(centavos), { aceitaZero: true })).toEqual({ centavos })
})

it('abrevia para o eixo', () => {
  expect(abreviarCentavos(150_000).replaceAll('\u00a0', ' ')).toBe('R$ 1,5 mil')
  expect(abreviarCentavos(0).replaceAll('\u00a0', ' ')).toBe('R$ 0')
  expect(abreviarCentavos(250).replaceAll('\u00a0', ' ')).toBe('R$ 2,50')
})
