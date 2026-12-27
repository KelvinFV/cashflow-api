import { describe, expect, it } from 'vitest'
import { formatarComSinal, lerCentavos } from './dinheiro'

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
