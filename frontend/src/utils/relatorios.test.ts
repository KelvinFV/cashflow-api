import { describe, expect, it } from 'vitest'
import type { GastoDaCategoria } from '../api/tipos'
import { resumo } from '../test/api'
import { compararComMedia, distribuirPorcentagens, formatarPorcentagem, montarFatias } from './relatorios'

describe('compararComMedia', () => {
  it.each([
    [{}, '12% acima da média dos 3 meses anteriores'],
    [{ variacaoPercentual: -8, mesesNaMedia: 2 }, '8% abaixo da média dos 2 meses anteriores'],
    [{ mesesNaMedia: 1 }, '12% acima do mês anterior'],
    [{ variacaoPercentual: 0 }, 'Quase igual à média dos 3 meses anteriores'],
    [{ variacaoPercentual: 0, despesasCentavos: 100_000, mesesNaMedia: 1 }, 'Igual ao mês anterior'],
    [{ variacaoPercentual: 1234 }, '1.234% acima da média dos 3 meses anteriores'],
    [
      { variacaoPercentual: null, mediaDespesasCentavos: 0 },
      'Os 3 meses anteriores não tiveram despesas',
    ],
    [
      { variacaoPercentual: null, mediaDespesasCentavos: null, mesesNaMedia: 0 },
      'Ainda não há meses anteriores para comparar',
    ],
  ])('%o vira "%s"', (mudanca, frase) => {
    expect(compararComMedia(resumo(mudanca))).toBe(frase)
  })
})

describe('distribuirPorcentagens', () => {
  it.each([
    [[1, 1, 1], [34, 33, 33]],
    // Arredondar cada uma daria 101.
    [[335, 335, 330], [34, 33, 33]],
    [[99_999, 1], [100, 0]],
    [[500], [100]],
    [[], []],
  ])('%o vira %o', (valores, esperado) => {
    expect(distribuirPorcentagens(valores)).toEqual(esperado)
  })

  it('não mostra 0% para quem teve gasto', () => {
    expect(formatarPorcentagem(0)).toBe('menos de 1%')
  })
})

describe('montarFatias', () => {
  const gastos = (quantas: number): GastoDaCategoria[] =>
    Array.from({ length: quantas }, (_, i) => ({
      categoria: { id: i + 1, nome: i === 0 ? 'Outros' : `Categoria ${i + 1}` },
      totalCentavos: 1000 - i,
      mediaCentavos: null,
    }))

  it('mostra até sete, cada uma com a sua cor', () => {
    const fatias = montarFatias(gastos(7))
    expect(fatias).toHaveLength(7)
    expect(new Set(fatias.map(({ cor }) => cor)).size).toBe(7)
  })

  it('junta o resto sem confundir com a categoria Outros e sem perder centavos', () => {
    const fatias = montarFatias(gastos(9))
    expect(fatias.map(({ nome }) => nome)).toEqual([
      'Outros',
      ...[2, 3, 4, 5, 6].map((n) => `Categoria ${n}`),
      'Outras categorias (3)',
    ])
    expect(fatias.reduce((soma, { totalCentavos }) => soma + totalCentavos, 0)).toBe(8964)
    expect(fatias.reduce((soma, { porcentagem }) => soma + porcentagem, 0)).toBe(100)
  })

  it('soma as médias das outras só quando todas existem', () => {
    const comMedia = gastos(9).map((gasto) => ({ ...gasto, mediaCentavos: 100 }))
    expect(montarFatias(comMedia).at(-1)?.mediaCentavos).toBe(300)
    comMedia[8] = { ...comMedia[8]!, mediaCentavos: null as unknown as number }
    expect(montarFatias(comMedia).at(-1)?.mediaCentavos).toBeNull()
  })

  it('dá nome ao gasto sem categoria', () => {
    expect(montarFatias([{ categoria: null, totalCentavos: 5, mediaCentavos: null }])[0]).toMatchObject({
      nome: 'Sem categoria',
      porcentagem: 100,
    })
  })
})
