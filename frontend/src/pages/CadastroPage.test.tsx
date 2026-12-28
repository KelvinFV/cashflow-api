import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '../test/usuario'
import { expect, it } from 'vitest'
import { App } from '../App'
import { ANA, simularApi } from '../test/api'

async function cadastrar() {
  window.location.hash = '#/cadastro'
  render(<App />)
  await userEvent.type(await screen.findByLabelText('Nome'), 'Ana')
  await userEvent.type(screen.getByLabelText('E-mail'), 'ana@exemplo.com')
  await userEvent.type(screen.getByLabelText('Senha'), 'senha-ficticia{Enter}')
}

it('cadastra sem enviar Authorization e já entra', async () => {
  const api = simularApi({ 'POST /api/auth/cadastro': () => [201, ANA] })
  await cadastrar()

  expect(await screen.findByRole('heading', { level: 1, name: 'Painel' })).toBeInTheDocument()
  const [pedido, ...outros] = api.enviados('POST /api/auth/cadastro')
  expect(outros).toHaveLength(0)
  expect(pedido?.autorizacao).toBeNull()
  expect(pedido?.corpo).toEqual({ nome: 'Ana', email: 'ana@exemplo.com', senha: 'senha-ficticia' })
})

it('mostra o e-mail repetido no campo de e-mail', async () => {
  simularApi({ 'POST /api/auth/cadastro': () => [409, { detail: 'Já existe um cadastro com esse e-mail.' }] })
  await cadastrar()

  const email = screen.getByLabelText('E-mail')
  await waitFor(() => expect(email).toHaveAccessibleDescription('Já existe um cadastro com esse e-mail.'))
  expect(email).toBeInvalid()
  expect(email).toHaveFocus()
  expect(screen.queryByRole('alert')).not.toBeInTheDocument()
})

it('não chama a API com campos vazios', async () => {
  const api = simularApi()
  window.location.hash = '#/cadastro'
  render(<App />)
  await userEvent.click(await screen.findByRole('button', { name: 'Criar cadastro' }))

  expect(screen.getByLabelText('Nome')).toHaveAccessibleDescription('Informe o nome.')
  expect(screen.getByLabelText('Nome')).toHaveFocus()
  expect(api.pedidos).toHaveLength(0)
})
