import { expect, it } from 'vitest'
import type { GastoDaCategoria } from '../api/tipos'
import { distribuirPorcentagens, montarFatias } from './relatorios'

/** Sorteio com semente (mulberry32): o caso que falhar se repete igual. */
function sorteio(semente: number) {
  let estado = semente
  return () => {
    estado = (estado + 0x6d2b79f5) | 0
    let t = Math.imul(estado ^ (estado >>> 15), 1 | estado)
    t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296
  }
}

/** Listas de 1 a 60 valores, de 1 centavo até ao teto de R$ 10 bilhões, misturando grandezas. */
function listas(quantas: number, semente: number): number[][] {
  const sortear = sorteio(semente)
  return Array.from({ length: quantas }, () =>
    Array.from({ length: 1 + Math.floor(sortear() * 60) }, () => Math.ceil(10 ** (sortear() * 12))),
  )
}

const somar = (valores: readonly number[]) => valores.reduce((soma, valor) => soma + valor, 0)

it('asPorcentagensDevemSomar100EFicarAMenosDeUmPontoDoValorExato', () => {
  for (const valores of listas(3000, 20261227)) {
    const total = somar(valores)
    const porcentagens = distribuirPorcentagens(valores)
    const caso = JSON.stringify(valores)
    expect(somar(porcentagens), caso).toBe(100)
    porcentagens.forEach((porcentagem, i) => {
      if (!Number.isInteger(porcentagem) || Math.abs(porcentagem - ((valores[i] ?? 0) / total) * 100) >= 1.000001) {
        throw new Error(`Posição ${i} com ${porcentagem}% em ${caso}`)
      }
    })
  }
})

it('deveAcertarTodaDivisaoExataEmCentesimos', () => {
  // 29/100*100 dá 28,999999999999996: o arredondamento do computador não pode tirar um ponto.
  for (let a = 1; a < 100; a++) expect(distribuirPorcentagens([a, 100 - a])).toEqual([a, 100 - a])
})

it('quemGastouMaisNuncaDeveTerPorcentagemMenor', () => {
  for (const valores of listas(2000, 7)) {
    const ordenados = [...valores].sort((a, b) => b - a)
    const porcentagens = distribuirPorcentagens(ordenados)
    expect(porcentagens, JSON.stringify(ordenados)).toEqual([...porcentagens].sort((a, b) => b - a))
  }
})

it('asFatiasDevemSomar100ENaoPerderCentavosComQualquerQuantidade', () => {
  for (const valores of listas(2000, 99)) {
    const gastos: GastoDaCategoria[] = [...valores]
      .sort((a, b) => b - a)
      .map((totalCentavos, i) => ({
        categoria: i === 3 ? null : { id: i + 1, nome: `Categoria ${i + 1}` },
        totalCentavos,
        mediaCentavos: null,
      }))
    const fatias = montarFatias(gastos)
    const caso = JSON.stringify(valores)
    expect(somar(fatias.map(({ porcentagem }) => porcentagem)), caso).toBe(100)
    expect(somar(fatias.map(({ totalCentavos }) => totalCentavos)), caso).toBe(somar(valores))
    expect(fatias.length, caso).toBe(Math.min(gastos.length, 7))
    expect(new Set(fatias.map(({ chave }) => chave)).size, caso).toBe(fatias.length)
    expect(new Set(fatias.map(({ cor }) => cor)).size, caso).toBe(fatias.length)
  }
})
