import { act, fireEvent, render, screen, waitFor } from '@testing-library/react'
import userEvent from '../test/usuario'
import { describe, expect, it } from 'vitest'
import { iniciarSessao } from '../api/sessao'
import { App } from '../App'
import { ANA, simularApi } from '../test/api'

const OUTRAS = ['Importar', 'Contas', 'Categorias', 'Regras']
const mais = () => screen.getByRole('button', { name: /^Mais/ })
const pagina = (name: string) => screen.findByRole('heading', { level: 1, name })

function abrir(hash: string, comSessao = true) {
  if (comSessao) iniciarSessao(ANA)
  window.location.hash = hash
  const api = simularApi({ 'POST /api/auth/login': () => [200, ANA], 'GET /api/importacoes/perfis': () => [200, []] })
  render(<App />)
  return api
}

describe('menu Mais', () => {
  it.each(['{Enter}', ' '])('deveAbrirEFecharComATecla "%s"', async (tecla) => {
    abrir('#/metas')
    act(() => mais().focus())
    await userEvent.keyboard(tecla)
    expect(mais()).toHaveAttribute('aria-expanded', 'true')
    await userEvent.keyboard(tecla)
    expect(mais()).toHaveAttribute('aria-expanded', 'false')
    expect(mais()).toHaveFocus()
  })

  it('devePassarPorTodasAsPaginasEFecharQuandoOFocoSai', async () => {
    abrir('#/metas')
    act(() => mais().focus())
    await userEvent.keyboard('{Enter}')
    for (const name of OUTRAS) {
      await userEvent.tab()
      expect(screen.getByRole('link', { name })).toHaveFocus()
      expect(mais()).toHaveAttribute('aria-expanded', 'true')
    }
    await userEvent.tab()
    expect(screen.getByRole('button', { name: 'Sair' })).toHaveFocus()
    expect(mais()).toHaveAttribute('aria-expanded', 'false')
  })

  it('deveIgnorarOEscComOMenuFechado', async () => {
    abrir('#/metas')
    act(() => screen.getByRole('link', { name: 'Metas' }).focus())
    await userEvent.keyboard('{Escape}')
    expect(screen.getByRole('link', { name: 'Metas' })).toHaveFocus()
  })

  it('deveContinuarFechadoAoVoltarParaAPaginaOndeFoiAberto', async () => {
    abrir('#/metas')
    await userEvent.click(mais())
    await userEvent.click(screen.getByRole('link', { name: 'Regras' }))
    await pagina('Regras')
    await act(async () => window.history.back())
    await pagina('Metas')
    await waitFor(() => expect(mais()).toHaveAttribute('aria-expanded', 'false'))
  })

  it('naoDeveReabrirComVoltarEAvancar', async () => {
    abrir('#/metas')
    await userEvent.click(screen.getByRole('link', { name: 'Contas' }))
    await pagina('Contas')
    await userEvent.click(mais())
    expect(mais()).toHaveAttribute('aria-expanded', 'true')
    await act(async () => window.history.back())
    await pagina('Metas')
    expect(mais()).toHaveAttribute('aria-expanded', 'false')
    await act(async () => window.history.forward())
    await pagina('Contas')
    expect(mais()).toHaveAttribute('aria-expanded', 'false')
  })

  it('deveFecharEDevolverOFocoAoEscolherAPaginaAtual', async () => {
    abrir('#/contas')
    await userEvent.click(mais())
    await userEvent.click(screen.getByRole('link', { name: 'Contas' }))
    expect(mais()).toHaveAttribute('aria-expanded', 'false')
    expect(mais()).toHaveFocus()
  })

  // O Safari não dá foco a um link clicado; o fireEvent também não.
  it.each(['Painel', 'Transações', 'Contas'])('deveFecharNoCliqueEm "%s" sem depender do foco', async (nome) => {
    abrir('#/?mes=2026-10')
    await userEvent.click(mais())
    expect(mais()).toHaveAttribute('aria-expanded', 'true')
    fireEvent.click(screen.getByRole('link', { name: nome }))
    expect(mais()).toHaveAttribute('aria-expanded', 'false')
    expect(await pagina(nome)).toBeInTheDocument()
  })

  it.each([
    ['#/contas', 'Mais, página atual: Contas'],
    ['#/regras', 'Mais, página atual: Regras'],
    ['#/', 'Mais'],
    ['#/orcamentos?mes=2026-10', 'Mais'],
  ])('em %s deveSeChamar "%s"', async (hash, nome) => {
    abrir(hash)
    await screen.findByRole('heading', { level: 1 })
    expect(mais()).toHaveAccessibleName(nome)
  })
})

it.each([
  ['#/', 'Painel'],
  ['#/?mes=2026-10', 'Painel'],
  ['#/orcamentos?mes=2026-10', 'Orçamentos'],
  ['#/categorias', 'Categorias'],
])('deveMarcarSoUmaPaginaComoAtualEm %s', async (hash, nome) => {
  abrir(hash)
  await pagina(nome)
  const atuais = screen.getAllByRole('link').filter((link) => link.getAttribute('aria-current') === 'page')
  expect(atuais.map(({ textContent }) => textContent)).toEqual([nome])
  expect(document.title).toBe(`${nome} | CashFlow`)
})

describe('endereços', () => {
  it.each([
    ['#/transacoes', 'Transações'],
    ['#/importar', 'Importar extrato'],
    ['#/contas', 'Contas'],
    ['#/categorias', 'Categorias'],
    ['#/regras', 'Regras'],
  ])('deveContinuarAbrindoOLinkAntigo %s', async (hash) => {
    abrir(hash)
    await screen.findByRole('heading', { level: 1 })
    expect(window.location.hash).toBe(hash)
    expect(screen.queryByRole('heading', { level: 1, name: 'Painel' })).not.toBeInTheDocument()
  })

  it.each(['#/nao-existe', '#/painel', '#/orcamentos/5', '#/entrar', '#/cadastro'])(
    'deveLevarAoPainelQuemJaEntrouEAbre %s',
    async (hash) => {
      abrir(hash)
      expect(await pagina('Painel')).toBeInTheDocument()
      expect(window.location.hash).toBe('#/')
    },
  )

  it.each(['#/', '#/?mes=2026-10', '#/orcamentos?mes=2026-10', '#/metas', '#/transacoes', '#/nao-existe'])(
    'devePedirLoginEDepoisAbrirOPainelComOEndereco %s',
    async (hash) => {
      const api = abrir(hash, false)
      expect(await screen.findByLabelText('E-mail')).toBeInTheDocument()
      expect(window.location.hash).toBe('#/entrar')
      expect(api.pedidos).toHaveLength(0)
      await userEvent.type(screen.getByLabelText('E-mail'), 'ana@exemplo.com')
      await userEvent.type(screen.getByLabelText('Senha'), 'x{Enter}')
      expect(await pagina('Painel')).toBeInTheDocument()
      expect(window.location.hash).toBe('#/')
    },
  )
})
