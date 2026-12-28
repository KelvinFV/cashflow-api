import { act, screen, waitFor, within } from '@testing-library/react'
import userEvent from '../test/usuario'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { iniciarSessao } from '../api/sessao'
import { ANA, respostaPresa, resumo } from '../test/api'
import { respirar } from '../test/importacao'
import {
  abrirPainel,
  bloco,
  blocosNaTela,
  BLOCOS,
  ESTABELECIMENTOS,
  EVOLUCAO,
  GASTOS,
  mesPedido,
  movimento,
  ORCAMENTOS,
  orcamentosCom,
  RESUMO,
} from '../test/painel'

const anterior = () => screen.getByRole('button', { name: 'Mês anterior' })
const proximo = () => screen.getByRole('button', { name: 'Próximo mês' })
/** O mês que os seletores mostram e o leitor de tela anuncia. */
const mesNaTela = (nome: string) =>
  waitFor(() =>
    expect(within(screen.getByRole('group', { name: 'Mês da página' })).getByRole('status')).toHaveTextContent(nome),
  )

beforeEach(() => {
  iniciarSessao(ANA)
  window.location.hash = '#/?mes=2026-12'
})
afterEach(() => {
  vi.useRealTimers()
  vi.unstubAllEnvs()
})

it('deveFicarComOUltimoMesQuandoAsRespostasChegamForaDeOrdem', async () => {
  const presas = Object.fromEntries(
    ['2026-12', '2026-11', '2026-10'].map((mes) => [mes, { resumo: respostaPresa(), orcamentos: respostaPresa() }]),
  )
  const api = abrirPainel({
    [RESUMO]: (pedido) => presas[mesPedido(pedido)]!.resumo.espera,
    [ORCAMENTOS]: (pedido) => presas[mesPedido(pedido)]!.orcamentos.espera,
  })
  await waitFor(() => expect(api.enviados(RESUMO)).toHaveLength(1))
  await userEvent.click(anterior())
  await userEvent.click(anterior())
  await waitFor(() => expect(api.enviados(RESUMO).map(mesPedido)).toEqual(['2026-12', '2026-11', '2026-10']))

  const responder = (mes: string, despesasCentavos: number, percentual: number) =>
    act(async () => {
      presas[mes]!.resumo.liberar(200, resumo({ mes, despesasCentavos }))
      presas[mes]!.orcamentos.liberar(200, orcamentosCom(percentual))
      await respirar()
    })
  await responder('2026-10', 10_100, 10)
  expect(bloco('Resumo do mês').getByText(/101,00/)).toBeInTheDocument()
  await responder('2026-12', 12_100, 12)
  await responder('2026-11', 11_100, 11)

  expect(bloco('Resumo do mês').getByText(/101,00/)).toBeInTheDocument()
  expect(bloco('Orçamentos do mês').getByText(/\(10%\)/)).toBeInTheDocument()
  expect(screen.queryByText(/121,00|111,00|\(11%\)|\(12%\)/)).not.toBeInTheDocument()
  expect(bloco('Orçamentos do mês').getByRole('link')).toHaveAttribute('href', '#/orcamentos?mes=2026-10')
})

it('devePedirOMesmoMesEmTodosOsBlocos', async () => {
  const api = abrirPainel()
  await mesNaTela('dezembro de 2026')
  await userEvent.click(proximo())
  await mesNaTela('janeiro de 2027')
  for (const [, rota] of BLOCOS) {
    await waitFor(() => expect(api.enviados(rota).map(mesPedido)).toEqual(['2026-12', '2027-01']))
  }
  expect(api.enviados(ESTABELECIMENTOS)[0]?.url.searchParams.get('limite')).toBe('5')
})

it('deveSeguirVoltarEAvancarDoNavegador', async () => {
  abrirPainel({ [RESUMO]: (pedido) => [200, resumo({ despesasCentavos: Number(mesPedido(pedido).slice(5)) * 1_000 })] })
  await blocosNaTela()
  await bloco('Resumo do mês').findByText(/120,00/)
  await userEvent.click(anterior())
  await bloco('Resumo do mês').findByText(/110,00/)
  await userEvent.selectOptions(screen.getByLabelText('Mês'), 'março')
  await bloco('Resumo do mês').findByText(/30,00/)

  await act(async () => window.history.back())
  await mesNaTela('novembro de 2026')
  expect(await bloco('Resumo do mês').findByText(/110,00/)).toBeInTheDocument()
  await act(async () => window.history.back())
  await mesNaTela('dezembro de 2026')
  expect(screen.getByLabelText('Mês')).toHaveDisplayValue('dezembro')
  await act(async () => window.history.forward())
  await act(async () => window.history.forward())
  await mesNaTela('março de 2026')
  expect(window.location.hash).toBe('#/?mes=2026-03')
})

describe('começo e fim da faixa', () => {
  it('devePararEmJaneiroDe1900', async () => {
    window.location.hash = '#/?mes=1900-02'
    const api = abrirPainel({ [EVOLUCAO]: () => [200, { meses: [movimento('1900-01', 5_000, 2_000)] }] })
    await userEvent.click(await screen.findByRole('button', { name: 'Mês anterior' }))
    await mesNaTela('janeiro de 1900')
    expect(anterior()).toBeDisabled()
    expect(proximo()).toBeEnabled()
    expect(screen.getByLabelText('Ano')).toHaveDisplayValue('1900')
    expect(within(screen.getByLabelText('Ano')).getAllByRole('option')[0]).toHaveTextContent('1900')
    expect(await screen.findByText('De janeiro de 1900 a janeiro de 1900')).toBeInTheDocument()
    expect(api.enviados(RESUMO).map(mesPedido)).toEqual(['1900-02', '1900-01'])
  })

  it('devePararEmDezembroDe2999', async () => {
    window.location.hash = '#/?mes=2999-11'
    const api = abrirPainel()
    await userEvent.click(await screen.findByRole('button', { name: 'Próximo mês' }))
    await mesNaTela('dezembro de 2999')
    expect(proximo()).toBeDisabled()
    expect(anterior()).toBeEnabled()
    expect(within(screen.getByLabelText('Ano')).getAllByRole('option').at(-1)).toHaveTextContent('2999')
    expect(api.enviados(RESUMO).map(mesPedido)).toEqual(['2999-11', '2999-12'])
  })
})

describe('sem mês válido no endereço', () => {
  it.each(['', '?mes=', '?mes=2026-00', '?mes=1899-12', '?mes=3000-01', '?mes=2026-1', '?mes=abc', '?mes=2026-12-01'])(
    'deveUsarOMesDoRelogioENuncaEnviarOInvalido: "%s"',
    async (busca) => {
      vi.useFakeTimers({ toFake: ['Date'], now: new Date(2026, 4, 15, 12) })
      window.location.hash = `#/${busca}`
      const api = abrirPainel()
      await mesNaTela('maio de 2026')
      await waitFor(() => expect(api.enviados(GASTOS)).toHaveLength(1))
      for (const [, rota] of BLOCOS) expect(api.enviados(rota).map(mesPedido)).toEqual(['2026-05'])
      await userEvent.click(proximo())
      await waitFor(() => expect(window.location.hash).toBe('#/?mes=2026-06'))
    },
  )

  it.each([
    ['2027-01-01T02:59:59Z', 'dezembro de 2026'],
    ['2027-01-01T03:00:00Z', 'janeiro de 2027'],
  ])('deveUsarOMesDeSaoPauloENaoOUtcEm %s', async (instante, nome) => {
    vi.stubEnv('TZ', 'America/Sao_Paulo')
    vi.useFakeTimers({ toFake: ['Date'], now: new Date(instante) })
    window.location.hash = '#/'
    abrirPainel()
    await mesNaTela(nome)
  })
})
