import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '../test/usuario'
import { beforeEach, expect, it } from 'vitest'
import { iniciarSessao } from '../api/sessao'
import type { Conta, ContaRequest } from '../api/tipos'
import { App } from '../App'
import { ANA, BANCO, PADARIA, pagina, simularApi, type Resposta } from '../test/api'

let contas: Conta[]

beforeEach(() => {
  contas = [BANCO]
  iniciarSessao(ANA)
  window.location.hash = '#/contas'
})

const dialogo = () => within(screen.getByRole('dialog'))

function simular() {
  return simularApi({
    'GET /api/contas': () => [200, contas],
    'GET /api/transacoes': () => [200, pagina([{ ...PADARIA, conta: { id: 5, nome: contas[0]?.nome ?? '' } }])],
    'POST /api/contas': ({ corpo }) => {
      const nova = { ...BANCO, ...(corpo as ContaRequest), id: 6 }
      contas = [...contas, nova]
      return [201, nova]
    },
    'PUT /api/contas/5': ({ corpo }) => {
      contas = [{ ...BANCO, ...(corpo as ContaRequest) }]
      return [200, contas[0]]
    },
    'DELETE /api/contas/5': () => {
      contas = []
      return [204]
    },
  })
}

it('cria uma conta e a mostra na lista', async () => {
  const api = simular()
  render(<App />)
  await userEvent.click(await screen.findByRole('button', { name: 'Nova conta' }))
  await userEvent.type(dialogo().getByLabelText('Nome'), 'Cartão azul')
  await userEvent.selectOptions(dialogo().getByLabelText('Tipo'), 'Cartão de crédito')
  await userEvent.click(dialogo().getByRole('button', { name: 'Criar conta' }))

  expect(await screen.findByText('Conta criada.')).toBeInTheDocument()
  expect(screen.getByText('Cartão azul').closest('li')).toHaveTextContent('Cartão de crédito')
  expect(api.enviados('POST /api/contas').map(({ corpo }) => corpo)).toEqual([{ nome: 'Cartão azul', tipo: 'CARTAO' }])
})

it('não cria uma conta sem nome', async () => {
  const api = simular()
  render(<App />)
  await userEvent.click(await screen.findByRole('button', { name: 'Nova conta' }))
  await userEvent.type(dialogo().getByLabelText('Nome'), '   {Enter}')

  expect(dialogo().getByLabelText('Nome')).toHaveAccessibleDescription('Informe o nome da conta.')
  expect(api.enviados('POST /api/contas')).toHaveLength(0)
})

it('edita a conta e atualiza o nome nas transações já carregadas', async () => {
  window.location.hash = '#/transacoes'
  const api = simular()
  render(<App />)
  await screen.findByText('Padaria')
  await userEvent.click(screen.getByRole('link', { name: 'Contas' }))
  await userEvent.click(await screen.findByRole('button', { name: 'Editar Banco' }))
  await userEvent.clear(dialogo().getByLabelText('Nome'))
  await userEvent.type(dialogo().getByLabelText('Nome'), 'Banco novo{Enter}')

  expect(await screen.findByText('Conta alterada.')).toBeInTheDocument()
  expect(api.enviados('PUT /api/contas/5')[0]?.corpo).toEqual({ nome: 'Banco novo', tipo: 'CORRENTE' })
  await userEvent.click(screen.getByRole('link', { name: 'Transações' }))
  expect(await screen.findByRole('cell', { name: 'Banco novo' })).toBeInTheDocument()
})

it('apaga a conta só depois da confirmação', async () => {
  const api = simular()
  render(<App />)
  await userEvent.click(await screen.findByRole('button', { name: 'Apagar Banco' }))
  await userEvent.click(dialogo().getByRole('button', { name: 'Cancelar' }))
  expect(api.enviados('DELETE /api/contas/5')).toHaveLength(0)

  await userEvent.click(screen.getByRole('button', { name: 'Apagar Banco' }))
  await userEvent.click(dialogo().getByRole('button', { name: 'Apagar' }))
  expect(await screen.findByText('Conta apagada.')).toBeInTheDocument()
  expect(screen.getByText('Nenhuma conta ainda')).toBeInTheDocument()
  expect(api.enviados('DELETE /api/contas/5')).toHaveLength(1)
})

it('explica no diálogo que a conta em uso não pode ser apagada', async () => {
  const api = simular()
  api.rotas['DELETE /api/contas/5'] = () => [409, { detail: 'A conta tem transações e não pode ser apagada.' }]
  render(<App />)
  await userEvent.click(await screen.findByRole('button', { name: 'Apagar Banco' }))
  await userEvent.click(dialogo().getByRole('button', { name: 'Apagar' }))

  expect(await dialogo().findByRole('alert')).toHaveTextContent('A conta tem transações e não pode ser apagada.')
  await waitFor(() => expect(dialogo().getByRole('button', { name: 'Cancelar' })).toBeEnabled())
  await userEvent.click(dialogo().getByRole('button', { name: 'Cancelar' }))
  expect(screen.getByText('Banco')).toBeInTheDocument()
  expect(screen.queryByText('Conta apagada.')).not.toBeInTheDocument()
})

it.each<[string, Resposta, string]>([
  ['o 409 do teto de contas', [409, { detail: 'Você chegou ao limite de 50 contas.' }], 'Você chegou ao limite de 50 contas.'],
  ['o 503 do banco cheio', [503, { detail: 'A demonstração está cheia.' }], 'A demonstração está cheia.'],
])('mostra no diálogo %s e guarda o que foi digitado', async (_, resposta, mensagem) => {
  const api = simular()
  api.rotas['POST /api/contas'] = () => resposta
  render(<App />)
  await userEvent.click(await screen.findByRole('button', { name: 'Nova conta' }))
  await userEvent.type(dialogo().getByLabelText('Nome'), 'Mais uma{Enter}')
  await waitFor(() => expect(dialogo().getByRole('alert').textContent).toBe(mensagem))
  expect(dialogo().getByLabelText('Nome')).toHaveValue('Mais uma')
  expect(screen.queryByText(/Acordando/)).not.toBeInTheDocument()
  expect(api.enviados('POST /api/contas')).toHaveLength(1)
})
