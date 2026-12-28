import { expect, it } from 'vitest'
import type { SugestaoDeLayout } from '../api/tipos'
import { conferirLayout, criarRascunho, layoutIntocado, maioriaPositiva, refazerRascunho } from './layoutCsv'

const SUGESTAO: SugestaoDeLayout = {
  separador: 'PONTO_E_VIRGULA',
  decimal: 'VIRGULA',
  temCabecalho: true,
  colunaData: 0,
  colunaDescricao: 1,
  colunaValor: 2,
  colunaDebito: null,
  colunaCredito: null,
  inverterSinal: true,
}

it('aponta colunas ausentes, repetidas e que o arquivo não tem', () => {
  const rascunho = { ...criarRascunho(SUGESTAO), colunaData: null, colunaDescricao: 1, colunaValor: 1 }
  expect(conferirLayout(rascunho, 3).erros).toEqual({
    'layout.colunaData': 'Escolha a coluna da data.',
    'layout.colunaValor': 'Esta coluna já está em Descrição. Escolha outra.',
  })
  expect(conferirLayout(criarRascunho(SUGESTAO), 2).erros).toEqual({ 'layout.colunaValor': 'Escolha a coluna do valor.' })
})

it('nunca envia valor junto com débito e crédito', () => {
  const duas = { ...criarRascunho(SUGESTAO), duasColunas: true, colunaDebito: 2, colunaCredito: 3 }
  expect(conferirLayout(duas, 4).layout).toEqual({
    ...SUGESTAO,
    colunaValor: null,
    colunaDebito: 2,
    colunaCredito: 3,
    inverterSinal: false,
  })
  expect(conferirLayout({ ...duas, duasColunas: false }, 4).layout).toEqual(SUGESTAO)
})

it('esquece as colunas com outro separador, mas não o sinal e os centavos escolhidos', () => {
  const atual = { ...criarRascunho(SUGESTAO), colunaData: 4, inverterSinal: false }
  const nova: SugestaoDeLayout = { ...SUGESTAO, separador: 'VIRGULA', decimal: 'PONTO', colunaData: null, colunaValor: 3 }
  expect(refazerRascunho(atual, SUGESTAO, nova)).toEqual({ ...criarRascunho(nova), inverterSinal: false })
})

it('com o mesmo separador, mantém o que a pessoa mudou e atualiza o resto', () => {
  const atual = { ...criarRascunho(SUGESTAO), colunaData: 4 }
  const nova: SugestaoDeLayout = { ...SUGESTAO, temCabecalho: false, colunaDescricao: 5, colunaData: 6 }
  expect(refazerRascunho(atual, SUGESTAO, nova)).toEqual({ ...criarRascunho(nova), colunaData: 4 })
  // Com um perfil, até o que é igual à sugestão foi escolhido.
  expect(refazerRascunho(atual, null, nova)).toEqual({ ...atual, temCabecalho: false })
})

it('sabe se a pessoa mudou a sugestão', () => {
  expect(layoutIntocado(criarRascunho(SUGESTAO), SUGESTAO)).toBe(true)
  expect(layoutIntocado({ ...criarRascunho(SUGESTAO), inverterSinal: false }, SUGESTAO)).toBe(false)
  expect(layoutIntocado({ ...criarRascunho(SUGESTAO), duasColunas: true }, SUGESTAO)).toBe(false)
})

it.each([
  { valores: ['12,50', '1.234,56', '-300,00'], esperado: true },
  { valores: ['R$ 12,50', '+3.00', '+ R$ 1'], esperado: true },
  { valores: ['12,50', '-3,00'], esperado: false },
  { valores: ['12,50', '', ''], esperado: true },
  { valores: ['-1,00', '−2,00', '(3,00)', '4,00-', '5,00 D', 'R$ -6,00'], esperado: false },
  { valores: ['0,00', 'PADARIA', '01/12/2026'], esperado: false },
  { valores: [], esperado: false },
])('reconhece a maioria positiva em $valores', ({ valores, esperado }) => {
  expect(maioriaPositiva(valores.map((valor) => ['x', valor]), 1)).toBe(esperado)
  expect(maioriaPositiva(valores.map((valor) => ['x', valor]), 9)).toBe(false)
})
