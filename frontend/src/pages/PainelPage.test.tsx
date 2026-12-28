import { act, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '../test/usuario'
import { beforeEach, expect, it } from 'vitest'
import { iniciarSessao } from '../api/sessao'
import { App } from '../App'
import { ANA, LAZER, MERCADO, orcamento, PADARIA, pagina, respostaPresa, resumo, simularApi, type Pedido } from '../test/api'
import { blocosNaTela } from '../test/painel'
import { mesAtual } from '../utils/meses'

const COM_REPETICAO = { timeout: 4000 }
const RESUMO = 'GET /api/relatorios/resumo'
const GASTOS = 'GET /api/relatorios/gastos-por-categoria'
const EVOLUCAO = 'GET /api/relatorios/evolucao'
const ESTABELECIMENTOS = 'GET /api/relatorios/maiores-estabelecimentos'

beforeEach(() => {
  iniciarSessao(ANA)
  window.location.hash = '#/?mes=2026-12'
})

const bloco = (name: string) => within(screen.getByRole('region', { name }))
const mesPedido = ({ url }: Pedido) => url.searchParams.get('mes')

it('mostra o mês inteiro, com os números dos gráficos também em texto', async () => {
  const api = simularApi({
    [GASTOS]: () => [
      200,
      {
        mes: '2026-12',
        totalCentavos: 112_000,
        categorias: [
          { categoria: MERCADO, totalCentavos: 84_000, mediaCentavos: null },
          { categoria: null, totalCentavos: 28_000, mediaCentavos: null },
        ],
      },
    ],
    [EVOLUCAO]: () => [
      200,
      { meses: [{ mes: '2026-12', receitasCentavos: 420_000, despesasCentavos: 112_000, saldoCentavos: 308_000 }] },
    ],
    [ESTABELECIMENTOS]: () => [
      200,
      { mes: '2026-12', estabelecimentos: [{ descricao: 'Feira', totalCentavos: 50_000, quantidade: 3 }] },
    ],
    'GET /api/orcamentos': () => [200, [orcamento({ situacao: 'ATENCAO', percentual: 80 })]],
  })
  render(<App />)

  expect(await screen.findByText(/12% acima da média dos 3 meses anteriores/)).toBeInTheDocument()
  await blocosNaTela()
  const itens = await bloco('Gastos por categoria').findAllByRole('listitem')
  expect(itens[0]).toHaveTextContent(/Mercado.*840,00.*75%/)
  expect(itens[1]).toHaveTextContent(/Sem categoria.*280,00.*25%/)
  expect(await bloco('Onde você mais gastou').findByText('3 transações')).toBeInTheDocument()

  await userEvent.click(await screen.findByText('Ver os números em tabela'))
  expect(screen.getByRole('row', { name: /dez\/26.*4\.200,00.*1\.120,00.*3\.080,00/ })).toBeInTheDocument()

  const orcamentos = bloco('Orçamentos do mês')
  expect(await orcamentos.findByText('Atenção')).toBeInTheDocument()
  expect(orcamentos.getByRole('link', { name: 'Ver orçamentos' })).toHaveAttribute('href', '#/orcamentos?mes=2026-12')
  expect(api.enviados(RESUMO).map(mesPedido)).toEqual(['2026-12'])
})

it.each(['#/', '#/?mes=2026-13'])('começa no mês atual com o endereço %s', async (endereco) => {
  window.location.hash = endereco
  const api = simularApi()
  render(<App />)
  await waitFor(() => expect(api.enviados(RESUMO)).toHaveLength(1))
  expect(api.enviados(RESUMO).map(mesPedido)).toEqual([mesAtual()])
})

it('não mostra dados do mês errado ao trocar rápido e guarda o mês no endereço', async () => {
  const novembro = respostaPresa()
  simularApi({
    [RESUMO]: (pedido) => {
      if (mesPedido(pedido) === '2026-11') return novembro.espera
      const despesasCentavos = mesPedido(pedido) === '2026-10' ? 10_000 : 12_000
      return [200, resumo({ despesasCentavos })]
    },
  })
  render(<App />)
  const numeros = () => bloco('Resumo do mês')
  await blocosNaTela()
  await numeros().findByText(/120,00/)

  await userEvent.click(screen.getByRole('button', { name: 'Mês anterior' }))
  await waitFor(() => expect(numeros().queryByText(/120,00/)).not.toBeInTheDocument())
  await userEvent.click(screen.getByRole('button', { name: 'Mês anterior' }))
  await numeros().findByText(/100,00/)
  await act(async () => novembro.liberar(200, resumo({ despesasCentavos: 11_000 })))

  expect(numeros().getByText(/100,00/)).toBeInTheDocument()
  expect(numeros().queryByText(/110,00/)).not.toBeInTheDocument()
  expect(window.location.hash).toBe('#/?mes=2026-10')
})

it('escolhe o mês e o ano nos seletores', async () => {
  simularApi()
  render(<App />)
  await userEvent.selectOptions(await screen.findByLabelText('Mês'), 'março')
  await userEvent.selectOptions(screen.getByLabelText('Ano'), '2025')
  await waitFor(() => expect(window.location.hash).toBe('#/?mes=2025-03'))
})

it('um bloco falha e se recupera sem atrapalhar os outros', async () => {
  const api = simularApi({ [ESTABELECIMENTOS]: () => [500, { detail: 'Erro inesperado.' }] })
  render(<App />)

  const comFalha = () => bloco('Onde você mais gastou')
  await blocosNaTela()
  expect(await comFalha().findByRole('alert', undefined, COM_REPETICAO)).toHaveTextContent('Erro inesperado.')
  expect(screen.getAllByRole('alert')).toHaveLength(1)
  expect(bloco('Resumo do mês').getByText('Receitas')).toBeInTheDocument()

  const antes = api.enviados(RESUMO).length
  api.rotas[ESTABELECIMENTOS] = () => [200, { mes: '2026-12', estabelecimentos: [] }]
  await userEvent.click(comFalha().getByRole('button', { name: 'Tentar de novo' }))
  expect(await comFalha().findByText('Nenhum gasto em dezembro de 2026.')).toBeInTheDocument()
  expect(api.enviados(RESUMO)).toHaveLength(antes)
})

it('orienta quem ainda não tem transações', async () => {
  simularApi({ 'GET /api/transacoes': () => [200, pagina([])] })
  render(<App />)
  expect(await screen.findByText('Nenhuma transação ainda')).toBeInTheDocument()
  expect(screen.getByRole('link', { name: 'Importar um extrato' })).toHaveAttribute('href', '#/importar')
  expect(screen.getByRole('link', { name: 'Lançar uma transação' })).toHaveAttribute('href', '#/transacoes')
  expect(screen.queryByRole('region', { name: 'Gastos por categoria' })).not.toBeInTheDocument()
})

it('avisa que o mês está vazio para quem tem dados', async () => {
  simularApi({
    [RESUMO]: () => [200, resumo({ receitasCentavos: 0, despesasCentavos: 0, saldoCentavos: 0, variacaoPercentual: -100 })],
  })
  render(<App />)
  expect(await screen.findByText(/Nenhuma transação em dezembro de 2026/)).toBeInTheDocument()
  expect(screen.queryByText('Nenhuma transação ainda')).not.toBeInTheDocument()
  expect(screen.queryByText(/100% abaixo/)).not.toBeInTheDocument()
})

it('busca os relatórios e os orçamentos de novo depois de mudar uma transação', async () => {
  const api = simularApi({
    'GET /api/categorias': () => [200, [LAZER, MERCADO]],
    'DELETE /api/transacoes/9': () => [204],
    'GET /api/transacoes': () => [200, pagina([PADARIA])],
  })
  render(<App />)
  await screen.findByText(/12% acima/)
  await userEvent.click(screen.getByRole('link', { name: 'Transações' }))
  await userEvent.click(await screen.findByRole('button', { name: 'Apagar Padaria' }))
  await userEvent.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Apagar' }))
  await screen.findByText('Transação apagada.')
  api.pedidos.length = 0

  await act(async () => window.history.back())
  await waitFor(() =>
    expect(api.pedidos.map(({ rota }) => rota)).toEqual(
      expect.arrayContaining([RESUMO, GASTOS, EVOLUCAO, ESTABELECIMENTOS, 'GET /api/orcamentos']),
    ),
  )
})
