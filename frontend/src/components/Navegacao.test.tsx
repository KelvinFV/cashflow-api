import { render, screen, within } from '@testing-library/react'
import userEvent from '../test/usuario'
import { beforeEach, expect, it } from 'vitest'
import { iniciarSessao } from '../api/sessao'
import { App } from '../App'
import { ANA, simularApi } from '../test/api'

beforeEach(() => {
  iniciarSessao(ANA)
  window.location.hash = '#/metas'
  simularApi()
  render(<App />)
})

const mais = () => screen.getByRole('button', { name: /^Mais/ })

it('leva a todas as páginas e marca a atual', () => {
  const links = within(screen.getByRole('navigation', { name: 'Principal' })).getAllByRole('link')
  expect(links.map((link) => link.getAttribute('href'))).toEqual(
    ['', 'transacoes', 'orcamentos', 'metas', 'importar', 'contas', 'categorias', 'regras'].map((rota) => `#/${rota}`),
  )
  expect(screen.getByRole('link', { name: 'Metas' })).toHaveAttribute('aria-current', 'page')
})

it('abre e fecha o menu Mais pelo teclado, devolvendo o foco', async () => {
  mais().focus()
  await userEvent.keyboard('{Enter}')
  expect(mais()).toHaveAttribute('aria-expanded', 'true')
  await userEvent.tab()
  expect(screen.getByRole('link', { name: 'Importar' })).toHaveFocus()
  await userEvent.keyboard('{Escape}')
  expect(mais()).toHaveAttribute('aria-expanded', 'false')
  expect(mais()).toHaveFocus()
})

it('fecha o menu ao escolher uma página e diz onde a pessoa está', async () => {
  await userEvent.click(mais())
  await userEvent.click(screen.getByRole('link', { name: 'Contas' }))
  expect(await screen.findByRole('heading', { level: 1, name: 'Contas' })).toHaveFocus()
  expect(mais()).toHaveAttribute('aria-expanded', 'false')
  expect(mais()).toHaveAccessibleName(/página atual: Contas/)
})

it('fecha o menu ao clicar fora', async () => {
  await userEvent.click(mais())
  await userEvent.click(screen.getByRole('heading', { level: 1 }))
  expect(mais()).toHaveAttribute('aria-expanded', 'false')
})
