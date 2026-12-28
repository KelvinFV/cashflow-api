import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, expect, it } from 'vitest'
import { iniciarSessao } from '../api/sessao'
import type { LinhaDaPrevia } from '../api/tipos'
import { ANA } from '../test/api'
import { abrir, clicar, comErro, duplicada, irAteColunas, irAtePrevia, linha, previa, titulo } from '../test/importacao'

const PREVER = 'POST /api/importacoes/previa'
const GRAVAR = 'POST /api/importacoes'
const comLinhas = (linhas: LinhaDaPrevia[]) => abrir({ [PREVER]: () => [200, previa(linhas)] })
/** Sem a linha dos títulos. */
const numeros = () =>
  within(screen.getByRole('table', { name: 'Linhas do arquivo' }))
    .getAllByRole('row')
    .slice(1)
    .map((tr) => Number(within(tr).getAllByRole('cell')[1]?.textContent?.replace(/\D/g, '')))

beforeEach(() => {
  iniciarSessao(ANA)
  window.location.hash = '#/importar'
})

it('deveFiltrarPorSituacaoEExplicarCadaLinha', async () => {
  abrir()
  await irAtePrevia()
  const filtros = within(screen.getByRole('group', { name: 'Mostrar' }))
  expect(filtros.getAllByRole('button').map((b) => b.textContent)).toEqual(['4 Todas', '2 Novas', '1 Duplicadas', '1 Com erro'])
  expect(filtros.getByRole('button', { name: /Todas/ })).toHaveAttribute('aria-pressed', 'true')
  expect(numeros()).toEqual([2, 3, 4, 5])
  expect(screen.getAllByRole('checkbox')).toHaveLength(2)

  await clicar(/Duplicadas/)
  expect(numeros()).toEqual([4])
  expect(screen.getByRole('row', { name: /COMPRA 4/ })).toHaveTextContent('Já existe nesta conta.')
  await clicar(/Com erro/)
  expect(numeros()).toEqual([5])
  expect(screen.getByRole('row', { name: /COMPRA 5/ })).toHaveTextContent(/Sem data.*Data inválida\..*Sem valor/)
  await clicar(/Novas/)
  expect(numeros()).toEqual([2, 3])
  expect(filtros.getByRole('button', { name: /Novas/ })).toHaveAttribute('aria-pressed', 'true')
})

it('deveAvisarQuandoOFiltroNaoTemLinhas', async () => {
  comLinhas([linha(2)])
  await irAtePrevia()
  await clicar(/Com erro/)
  expect(screen.getByText('Nenhuma linha nesta situação')).toBeInTheDocument()
  expect(screen.getByRole('button', { name: 'Importar 1 transação' })).toBeEnabled()
})

it.each([
  { caso: 'só duplicadas', linhas: [duplicada(2), duplicada(3)] },
  { caso: 'só erros', linhas: [comErro(2), comErro(3)] },
])('deveDesabilitarAImportacaoCom $caso', async ({ linhas }) => {
  const api = comLinhas(linhas)
  await irAtePrevia()
  expect(screen.getByText('Nenhuma transação nova neste arquivo.')).toBeInTheDocument()
  expect(screen.queryByRole('checkbox')).not.toBeInTheDocument()
  expect(screen.queryByRole('button', { name: 'Marcar todas' })).not.toBeInTheDocument()
  const importar = screen.getByRole('button', { name: 'Importar 0 transações' })
  expect(importar).toBeDisabled()
  await userEvent.click(importar)
  expect(api.enviados(GRAVAR)).toHaveLength(0)
})

it('deveMarcarEDesmarcarTodasAsNovasDeTodasAsPaginas', async () => {
  const api = comLinhas([...Array.from({ length: 60 }, (_, i) => linha(i + 2)), duplicada(100)])
  await irAtePrevia()
  await clicar('Desmarcar todas')
  expect(screen.getByRole('button', { name: 'Importar 0 transações' })).toBeDisabled()
  expect(screen.getByText('0 marcadas para importar')).toBeInTheDocument()
  await clicar('Próxima')
  expect(numeros()).toHaveLength(11)
  screen.getAllByRole('checkbox').forEach((caixa) => expect(caixa).not.toBeChecked())
  await userEvent.click(screen.getByRole('checkbox', { name: /linha 61,/ }))
  await clicar('Importar 1 transação')
  await titulo('1 transação importada')
  const { ignorar } = api.enviados(GRAVAR)[0]?.partes?.dados as { ignorar: number[] }
  expect(ignorar).toEqual([...Array.from({ length: 59 }, (_, i) => i + 2), 100])
})

it('deveRemarcarTodas', async () => {
  abrir()
  await irAtePrevia()
  await clicar('Desmarcar todas')
  await clicar('Marcar todas')
  screen.getAllByRole('checkbox').forEach((caixa) => expect(caixa).toBeChecked())
  expect(screen.getByRole('button', { name: 'Importar 2 transações' })).toBeEnabled()
})

it('deveVoltarAPrimeiraPaginaAoTrocarOFiltro', async () => {
  comLinhas(Array.from({ length: 120 }, (_, i) => (i % 2 ? duplicada(i + 2) : linha(i + 2))))
  await irAtePrevia()
  await clicar('Próxima')
  await clicar('Próxima')
  expect(numeros()[0]).toBe(102)
  await clicar(/Duplicadas/)
  expect(numeros()[0]).toBe(3)
  expect(screen.getByText('60 linhas, página 1 de 2')).toBeInTheDocument()
})

it('deveDesenharSoUmaPaginaDe5000Linhas', async () => {
  const api = comLinhas(Array.from({ length: 5000 }, (_, i) => linha(i + 2)))
  await irAtePrevia()
  expect(numeros()).toHaveLength(50)
  expect(screen.getByText('5.000 linhas, página 1 de 100')).toBeInTheDocument()
  expect(screen.getByRole('button', { name: 'Anterior' })).toHaveAttribute('aria-disabled', 'true')
  await userEvent.click(screen.getByRole('checkbox', { name: /linha 2,/ }))
  await clicar('Próxima')
  expect(numeros()[0]).toBe(52)
  await clicar('Importar 4.999 transações')
  await screen.findByText('Desmarcadas por você')
  expect(api.enviados(GRAVAR)[0]?.partes?.dados).toMatchObject({ ignorar: [2] })
})

it('deveAnunciarOResumoEFocarOTituloAoVoltarEAvancar', async () => {
  abrir()
  await irAteColunas()
  expect(await titulo('Diga o que é cada coluna')).toHaveFocus()
  await clicar('Voltar')
  expect(await titulo('Escolha a conta e o arquivo')).toHaveFocus()
  await clicar('Continuar')
  expect(await titulo('Diga o que é cada coluna')).toHaveFocus()
  await clicar('Ver a prévia')
  expect(await titulo('Confira antes de importar')).toHaveFocus()
  const resumo = '2 transações novas, 1 duplicada, 1 linha com erro.'
  expect(screen.getAllByRole('status').some((regiao) => regiao.textContent === resumo)).toBe(true)
  expect(screen.getByText('Prévia')).toHaveAttribute('aria-current', 'step')
  await clicar('Voltar')
  expect(await titulo('Diga o que é cada coluna')).toHaveFocus()
})
