import { expect, it } from 'vitest'
import { LAZER, MERCADO, meta, orcamento } from '../test/api'
import { textoDoQueFalta } from './metas'
import { categoriasSemOrcamento, maisApertados, resumirCopia, situacaoNaTela, textoDoRestante } from './orcamentos'

/** O Intl separa "R$" do número com espaço que não quebra. */
const comum = (texto: string) => texto.replaceAll('\u00a0', ' ')

it.each([
  [32_000, 'Resta R$ 180,00'],
  [50_000, 'Chegou ao limite'],
  [52_050, 'Passou R$ 20,50'],
])('com gasto de %i centavos em 50000 diz "%s"', (gastoCentavos, texto) => {
  expect(comum(textoDoRestante(orcamento({ gastoCentavos })))).toBe(texto)
})

it.each([
  [125_000, 'Falta R$ 3.750,00'],
  [500_000, 'Valor completo'],
  [500_100, 'R$ 1,00 além da meta'],
])('com %i centavos guardados em 500000 diz "%s"', (valorGuardadoCentavos, texto) => {
  expect(comum(textoDoQueFalta(meta({ valorGuardadoCentavos })))).toBe(texto)
})

it.each([
  [49_999, 'ATENCAO', 'ATENCAO'],
  [50_000, 'ESTOURADO', 'NO_LIMITE'],
  [50_001, 'ESTOURADO', 'ESTOURADO'],
] as const)('com gasto de %i em 50000, a situação %s da API aparece como %s', (gastoCentavos, situacao, esperada) => {
  expect(situacaoNaTela(orcamento({ gastoCentavos, situacao }))).toBe(esperada)
})

it('oferece só as categorias sem orçamento', () => {
  expect(categoriasSemOrcamento([LAZER, MERCADO], [orcamento()])).toEqual([LAZER])
})

it('põe os mais apertados primeiro sem mexer na lista original', () => {
  const lista = [orcamento({ id: 1, percentual: 10 }), orcamento({ id: 2, percentual: 130 })]
  expect(maisApertados(lista, 1).map(({ id }) => id)).toEqual([2])
  expect(lista.map(({ id }) => id)).toEqual([1, 2])
})

it('diz quantos foram copiados', () => {
  expect(resumirCopia(3, '2026-11')).toBe('3 orçamentos copiados de novembro de 2026.')
  expect(resumirCopia(1, '2026-11')).toBe('1 orçamento copiado de novembro de 2026.')
  expect(resumirCopia(0, '2026-11')).toMatch(/^Nada para copiar/)
})
