import { act, screen, waitFor } from '@testing-library/react'
import userEvent from '../test/usuario'
import { beforeEach, expect, it, vi } from 'vitest'
import { iniciarSessao } from '../api/sessao'
import { ANA } from '../test/api'
import { respirar } from '../test/importacao'
import { recarregarPagina } from '../utils/navegador'
import { abrirPainel, bloco, blocosNaTela, categoriasComGasto, COM_REPETICAO, EVOLUCAO, GASTOS, gastos, movimento } from '../test/painel'

// O jsdom não recarrega a página nem deixa trocar o location.reload.
vi.mock('../utils/navegador', () => ({ recarregarPagina: vi.fn() }))

/** O arquivo dos gráficos, que o site baixa à parte. */
const arquivo = { chega: false, pedidos: 0 }

const FALHA = 'O gráfico não carregou. Tente de novo ou recarregue a página.'

beforeEach(() => {
  arquivo.chega = false
  arquivo.pedidos = 0
  // Registrado a cada teste: o que um deles baixou não pode servir ao outro.
  vi.resetModules()
  vi.doMock('../components/painel/Graficos', () => {
    arquivo.pedidos++
    if (!arquivo.chega) throw new TypeError('Failed to fetch dynamically imported module')
    return { GraficoDeGastos: () => 'rosca', GraficoDaEvolucao: () => 'barras' }
  })
  iniciarSessao(ANA)
  window.location.hash = '#/?mes=2026-12'
})

it('deveManterOsNumerosEmTextoQuandoOArquivoDosGraficosNaoChega', async () => {
  const api = abrirPainel({
    [GASTOS]: () => gastos(categoriasComGasto(2)),
    [EVOLUCAO]: () => [200, { meses: [movimento('2026-12', 10_000, 4_000)] }],
  })
  const rosca = () => bloco('Gastos por categoria')
  const barras = () => bloco('Receitas e despesas mês a mês')
  await blocosNaTela()
  expect(await rosca().findByRole('alert', undefined, COM_REPETICAO)).toHaveTextContent(FALHA)
  expect(barras().getByRole('alert')).toHaveTextContent(FALHA)
  expect(screen.getAllByRole('alert')).toHaveLength(2)
  expect(rosca().getAllByRole('listitem')).toHaveLength(2)
  expect(rosca().getByText('Total gasto')).toBeInTheDocument()
  expect(barras().getByText('Ver os números em tabela')).toBeInTheDocument()

  await userEvent.click(rosca().getByRole('button', { name: 'Recarregar a página' }))
  expect(recarregarPagina).toHaveBeenCalledOnce()

  // Um botão serve para os dois gráficos, sem buscar os números de novo.
  arquivo.chega = true
  api.pedidos.length = 0
  await userEvent.click(rosca().getByRole('button', { name: 'Tentar de novo' }))
  expect(await rosca().findByText('rosca')).toBeInTheDocument()
  expect(barras().getByText('barras')).toBeInTheDocument()
  expect(screen.getByRole('region', { name: 'Gastos por categoria' })).toHaveFocus()
  expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  expect(api.pedidos).toHaveLength(0)
})

it('deveGuardarOLugarDoGraficoEnquantoOCodigoDeleBaixa', async () => {
  let entregar = () => {}
  const chegada = new Promise<void>((resolver) => (entregar = resolver))
  vi.doMock('../components/painel/Graficos', async () => {
    await chegada
    return { GraficoDeGastos: () => 'rosca', GraficoDaEvolucao: () => 'barras' }
  })
  abrirPainel({ [GASTOS]: () => gastos(categoriasComGasto(2)) })
  await blocosNaTela()
  await bloco('Gastos por categoria').findByText('Total gasto')
  const lugar = document.querySelector('.grafico-rosca')
  expect(lugar).toHaveClass('grafico-esperando')
  entregar()
  expect(await bloco('Gastos por categoria').findByText('rosca')).toBeInTheDocument()
  expect(lugar).not.toHaveClass('grafico-esperando')
})

it('naoDeveMostrarFalhaDeGraficoOndeNaoHaGrafico', async () => {
  abrirPainel()
  await blocosNaTela()
  await bloco('Gastos por categoria').findByText('Nenhum gasto em dezembro de 2026.')
  await waitFor(() => expect(arquivo.pedidos).toBeGreaterThan(1), COM_REPETICAO)
  await act(respirar)
  expect(screen.queryByRole('alert')).not.toBeInTheDocument()
})
