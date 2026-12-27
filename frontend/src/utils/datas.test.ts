import { expect, it } from 'vitest'
import { FORA_DA_FAIXA, foraDaFaixa, formatarData, hojeLocal, validarPeriodo } from './datas'

it('não desloca o dia', () => {
  expect(formatarData('2026-01-10')).toBe('10/01/2026')
  expect(hojeLocal(new Date(2026, 0, 5, 23, 59))).toBe('2026-01-05')
  expect(hojeLocal(new Date(2026, 0, 5, 0, 0))).toBe('2026-01-05')
})

it('confere o período', () => {
  expect(validarPeriodo('', '')).toEqual({})
  expect(validarPeriodo('2026-01-01', '2026-01-01')).toEqual({})
  expect(validarPeriodo('2026-01-02', '2026-01-01').de).toBeTruthy()
  expect(validarPeriodo('0002-01-02', '').de).toBeTruthy()
  expect(validarPeriodo('', '3000-01-01')).toEqual({ ate: FORA_DA_FAIXA })
})

it('aceita só datas de 1900 a 2999, como a API', () => {
  expect(['1900-01-01', '2999-12-31', ''].map(foraDaFaixa)).toEqual([false, false, false])
  expect(['1899-12-31', '3000-01-01', '10000-01-01'].map(foraDaFaixa)).toEqual([true, true, true])
})
