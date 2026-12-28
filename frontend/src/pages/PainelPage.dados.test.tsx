import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '../test/usuario'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { iniciarSessao } from '../api/sessao'
import type { GastoDaCategoria, ResumoMensal } from '../api/tipos'
import { ANA, orcamento, pagina, resumo } from '../test/api'
import {
  abrirPainel,
  bloco,
  blocosNaTela,
  categoriasComGasto,
  EVOLUCAO,
  GASTOS,
  gastos,
  movimento,
  ORCAMENTOS,
  orcamentosCom,
  RESUMO,
  TRANSACOES,
} from '../test/painel'

beforeEach(() => {
  // Dezembro de 2026 já terminou: o texto do resumo não pode depender do dia em que a suíte roda.
  vi.useFakeTimers({ toFake: ['Date'], now: new Date(2027, 1, 15, 12) })
  iniciarSessao(ANA)
  window.location.hash = '#/?mes=2026-12'
})
afterEach(() => {
  vi.useRealTimers()
})

describe('resumo', () => {
  /** O que está escrito embaixo de um termo do resumo. */
  async function escritoEm(termo: string) {
    await blocosNaTela()
    return (await bloco('Resumo do mês').findByText(termo)).closest('div')
  }

  it.each<[string, Partial<ResumoMensal>, string]>([
    [
      'média null',
      { mediaDespesasCentavos: null, mesesNaMedia: 0, variacaoPercentual: null },
      'DespesasR$ 1.120,00Ainda não há meses anteriores para comparar',
    ],
    [
      'média zero em 3 meses',
      { mediaDespesasCentavos: 0, mesesNaMedia: 3, variacaoPercentual: null },
      'DespesasR$ 1.120,00Os 3 meses anteriores não tiveram despesas',
    ],
    [
      'média zero em 1 mês',
      { mediaDespesasCentavos: 0, mesesNaMedia: 1, variacaoPercentual: null },
      'DespesasR$ 1.120,00O mês anterior não teve despesas',
    ],
    [
      '1 mês na média',
      { mediaDespesasCentavos: 140_000, mesesNaMedia: 1, variacaoPercentual: -20 },
      'DespesasR$ 1.120,0020% abaixo do mês anterior (R$ 1.400,00)',
    ],
    [
      '2 meses na média',
      { mediaDespesasCentavos: 100_000, mesesNaMedia: 2, variacaoPercentual: 12 },
      'DespesasR$ 1.120,0012% acima da média dos 2 meses anteriores (R$ 1.000,00)',
    ],
    [
      'variação que arredonda para zero',
      { mediaDespesasCentavos: 112_001, mesesNaMedia: 3, variacaoPercentual: 0 },
      'DespesasR$ 1.120,00Quase igual à média dos 3 meses anteriores (R$ 1.120,01)',
    ],
  ])('deveCompararAsDespesasCom: %s', async (_, mudanca, texto) => {
    abrirPainel({ [RESUMO]: () => [200, resumo(mudanca)] })
    expect((await escritoEm('Despesas'))?.textContent?.replaceAll('\u00a0', ' ')).toBe(texto)
  })

  it.each([
    [-7_050, 'Saldo−R$ 70,50Saiu mais do que entrou'],
    [0, 'SaldoR$ 0,00Entrou o mesmo que saiu'],
    [7_050, 'Saldo+R$ 70,50Entrou mais do que saiu'],
  ])('deveDizerOSinalDoSaldoTambemEmTexto: %i', async (saldoCentavos, texto) => {
    abrirPainel({ [RESUMO]: () => [200, resumo({ saldoCentavos })] })
    expect((await escritoEm('Saldo'))?.textContent?.replaceAll('\u00a0', ' ')).toBe(texto)
  })
})

describe('mês que ainda não terminou', () => {
  it.each([
    ['2027-01', '12% acima da média dos 3 meses anteriores (R$ 1.000,00)'],
    ['2027-02', '12% acima da média dos 3 meses anteriores (R$ 1.000,00). O mês ainda não terminou.'],
    ['2027-03', '12% acima da média dos 3 meses anteriores (R$ 1.000,00). O mês ainda não terminou.'],
  ])('em %s, com o relógio em fevereiro de 2027, deveDizer "%s"', async (mes, texto) => {
    window.location.hash = `#/?mes=${mes}`
    abrirPainel()
    const comparacao = await screen.findByText(/12% acima da média/)
    expect(comparacao.textContent?.replaceAll('\u00a0', ' ')).toBe(texto)
  })

  it('naoDeveAvisarSemMediaParaComparar', async () => {
    window.location.hash = '#/?mes=2027-02'
    abrirPainel({
      [RESUMO]: () => [200, resumo({ mediaDespesasCentavos: null, mesesNaMedia: 0, variacaoPercentual: null })],
    })
    expect(await screen.findByText('Ainda não há meses anteriores para comparar')).toBeInTheDocument()
    expect(screen.queryByText(/ainda não terminou/)).not.toBeInTheDocument()
  })
})

describe('mês com pouca coisa', () => {
  it('deveMostrarOMesSoComReceitaSemDizerQueEstaVazio', async () => {
    abrirPainel({
      [RESUMO]: () => [
        200,
        resumo({ receitasCentavos: 90_000, despesasCentavos: 0, saldoCentavos: 90_000, variacaoPercentual: -100 }),
      ],
      [EVOLUCAO]: () => [200, { meses: [movimento('2026-12', 90_000, 0)] }],
    })
    await blocosNaTela()
    expect(await bloco('Resumo do mês').findByText(/100% abaixo da média/)).toBeInTheDocument()
    expect(screen.queryByText(/Nenhuma transação/)).not.toBeInTheDocument()
    expect(await bloco('Gastos por categoria').findByText('Nenhum gasto em dezembro de 2026.')).toBeInTheDocument()
    expect(await screen.findByText('Ver os números em tabela')).toBeInTheDocument()
  })

  it('deveMostrarOMesVazioSemEsconderAEvolucaoDosOutros', async () => {
    abrirPainel({
      [RESUMO]: () => [200, resumo({ receitasCentavos: 0, despesasCentavos: 0, saldoCentavos: 0 })],
      [EVOLUCAO]: () => [200, { meses: [movimento('2026-11', 0, 4_000), movimento('2026-12', 0, 0)] }],
    })
    expect(await screen.findByText(/Nenhuma transação em dezembro de 2026/)).toBeInTheDocument()
    expect(screen.queryByText(/média|Entrou|Saiu mais/)).not.toBeInTheDocument()
    expect(await screen.findByText('De novembro de 2026 a dezembro de 2026')).toBeInTheDocument()
  })

  it('deveManterOsOrcamentosDeQuemNaoTemTransacoes', async () => {
    abrirPainel({ [TRANSACOES]: () => [200, pagina([])], [ORCAMENTOS]: () => [200, [orcamento()]] })
    expect(await screen.findByText('Nenhuma transação ainda')).toBeInTheDocument()
    expect(await bloco('Orçamentos do mês').findByText('Mercado')).toBeInTheDocument()
    expect(screen.queryByRole('region', { name: 'Resumo do mês' })).not.toBeInTheDocument()
  })
})

describe('orçamentos', () => {
  it('deveMostrarSoOsCincoMaisApertadosEDizerQuantosHa', async () => {
    abrirPainel({ [ORCAMENTOS]: () => [200, orcamentosCom(10, 130, 79, 80, 100, 0, 95)] })
    await blocosNaTela()
    const itens = await bloco('Orçamentos do mês').findAllByRole('listitem')
    expect(itens.map((item) => /\((\d+)%\)/.exec(item.textContent ?? '')?.[1])).toEqual(['130', '100', '95', '80', '79'])
    expect(itens.map((item) => /Estourado|No limite|Atenção|OK/.exec(item.textContent ?? '')?.[0])).toEqual([
      'Estourado',
      'No limite',
      'Atenção',
      'Atenção',
      'OK',
    ])
    expect(bloco('Orçamentos do mês').getByRole('link', { name: 'Ver todos os 7 orçamentos' })).toBeInTheDocument()
  })

  it('naoDeveFalarEmTodosQuandoOsCincoCabem', async () => {
    abrirPainel({ [ORCAMENTOS]: () => [200, orcamentosCom(1, 2, 3, 4, 5)] })
    await blocosNaTela()
    expect(await bloco('Orçamentos do mês').findAllByRole('listitem')).toHaveLength(5)
    expect(bloco('Orçamentos do mês').getByRole('link', { name: 'Ver orçamentos' })).toBeInTheDocument()
  })
})

describe('gastos por categoria', () => {
  async function linhas(categorias: GastoDaCategoria[]) {
    abrirPainel({ [GASTOS]: () => gastos(categorias) })
    await blocosNaTela()
    const itens = await bloco('Gastos por categoria').findAllByRole('listitem')
    return itens.map((item) => {
      const porcentagem = item.querySelector('.valores-numeros small')?.textContent ?? ''
      return {
        nome: item.querySelector('.valores-nome')?.textContent,
        porcentagem: porcentagem === 'menos de 1%' ? 0 : Number(porcentagem.replace('%', '')),
        texto: item.textContent?.replaceAll('\u00a0', ' '),
      }
    })
  }
  const soma = (lista: { porcentagem: number }[]) => lista.reduce((total, { porcentagem }) => total + porcentagem, 0)

  it.each([
    [1, 1, 'Categoria 1'],
    [7, 7, 'Categoria 7'],
    [8, 7, 'Outras categorias (2)'],
    [40, 7, 'Outras categorias (34)'],
  ])('com %i categorias deveMostrar %i linhas somando 100%', async (quantas, naTela, ultima) => {
    const lista = await linhas(categoriasComGasto(quantas))
    expect(lista).toHaveLength(naTela)
    expect(lista.at(-1)?.nome).toBe(ultima)
    expect(soma(lista)).toBe(100)
  })

  it('deveMostrarAMediaDeCadaCategoriaESomarADasOutras', async () => {
    const categorias = categoriasComGasto(8).map((gasto, i) => ({ ...gasto, mediaCentavos: (i + 1) * 1_000 }))
    categorias[1]!.mediaCentavos = 0
    const textos = (await linhas(categorias)).map(({ texto }) => texto)
    expect(textos[0]).toMatch(/^Categoria 1 média R\$ 10,00R\$ 1\.000,00/)
    expect(textos[1]).toMatch(/^Categoria 2 média R\$ 0,00/)
    expect(textos.at(-1)).toMatch(/^Outras categorias \(2\) média R\$ 150,00/)
  })

  it('deveOmitirAMediaQueNaoExisteEADasOutrasQuandoFaltaUma', async () => {
    const categorias = categoriasComGasto(8).map((gasto, i) => ({ ...gasto, mediaCentavos: i === 7 ? null : 1_000 }))
    const textos = (await linhas(categorias)).map(({ texto }) => texto)
    expect(textos.filter((texto) => texto?.includes('média'))).toHaveLength(6)
    expect(textos.at(-1)).not.toContain('média')
  })

  it('deveSepararACategoriaOutrosDoGrupoDasOutras', async () => {
    const categorias = categoriasComGasto(9)
    categorias[2]!.categoria = { id: 3, nome: 'Outros' }
    categorias[4]!.categoria = null
    const nomes = (await linhas(categorias)).map(({ nome }) => nome)
    expect(nomes).toEqual([
      'Categoria 1',
      'Categoria 2',
      'Outros',
      'Categoria 4',
      'Sem categoria',
      'Categoria 6',
      'Outras categorias (3)',
    ])
  })

  it('naoDeveMostrarZeroPorCentoParaQuemTeveGasto', async () => {
    const [grande, pequena] = categoriasComGasto(2)
    const lista = await linhas([
      { ...grande!, totalCentavos: 9_999_999 },
      { ...pequena!, totalCentavos: 1 },
    ])
    expect(lista.map(({ texto }) => texto)).toEqual(['Categoria 1R$ 99.999,99100%', 'Categoria 2R$ 0,01menos de 1%'])
  })
})

it('deveMostrarNaTabelaSaldoNegativoESoOsMesesQueExistem', async () => {
  window.location.hash = '#/?mes=1900-03'
  abrirPainel({
    [EVOLUCAO]: () => [
      200,
      { meses: [movimento('1900-01', 10_000, 25_050), movimento('1900-02', 0, 0), movimento('1900-03', 500, 0)] },
    ],
  })
  await userEvent.click(await screen.findByText('Ver os números em tabela'))
  expect(screen.getByText('De janeiro de 1900 a março de 1900')).toBeInTheDocument()
  const regiao = screen.getByRole('region', { name: 'Receitas, despesas e saldo por mês' })
  const textos = within(regiao)
    .getAllByRole('row')
    .slice(1)
    .map((linha) => within(linha).getAllByRole('cell').map(({ textContent }) => textContent?.replaceAll('\u00a0', ' ')))
  expect(textos).toEqual([
    ['R$ 100,00', 'R$ 250,50', '−R$ 150,50'],
    ['R$ 0,00', 'R$ 0,00', 'R$ 0,00'],
    ['R$ 5,00', 'R$ 0,00', '+R$ 5,00'],
  ])
  expect(within(regiao).getAllByRole('rowheader').map(({ textContent }) => textContent)).toEqual([
    'jan/00',
    'fev/00',
    'mar/00',
  ])
  await waitFor(() => expect(regiao).toHaveAttribute('tabindex', '0'))
})
