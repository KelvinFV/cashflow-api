import { expect, it } from 'vitest'
import { anosDoSeletor, ehMes, mesAtual, mesCurto, nomeDoMes, somarMeses } from './meses'

it('usa o mês do relógio local, mesmo na virada', () => {
  expect(mesAtual(new Date(2026, 11, 31, 23, 59))).toBe('2026-12')
  expect(mesAtual(new Date(2027, 0, 1, 0, 0))).toBe('2027-01')
})

it.each([
  ['2026-12', 1, '2027-01'],
  ['2027-01', -1, '2026-12'],
  ['2026-05', -12, '2025-05'],
  ['1900-01', -1, null],
  ['2999-12', 1, null],
])('soma a %s %i mês e chega a %s', (mes, quantidade, esperado) => {
  expect(somarMeses(mes, quantidade)).toBe(esperado)
})

it.each([null, '', '2026', '2026-1', '2026-13', '2026-00', '1899-12', '3000-01', '2026-12-01', 'abc'])(
  'recusa "%s" como mês',
  (texto) => expect(ehMes(texto)).toBe(false),
)

it('escreve o mês por extenso e abreviado', () => {
  expect(nomeDoMes('2026-03')).toBe('março de 2026')
  expect(mesCurto('2026-12')).toBe('dez/26')
})

it('oferece anos em volta do escolhido, sem sair da faixa nem listar séculos', () => {
  expect(anosDoSeletor('2020-01', '2026-12')).toEqual(expect.arrayContaining([2010, 2020, 2026, 2031]))
  expect(anosDoSeletor('1900-01', '1950-01')[0]).toBe(1900)
  const longe = anosDoSeletor('2999-12', '2026-12')
  expect(longe.at(-1)).toBe(2999)
  expect(longe.length).toBeLessThan(20)
})
