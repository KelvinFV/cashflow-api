import { render, screen, within } from '@testing-library/react'
import userEvent from '../test/usuario'
import { beforeEach, expect, it } from 'vitest'
import { iniciarSessao } from '../api/sessao'
import type { Categoria, CategoriaRequest } from '../api/tipos'
import { App } from '../App'
import { ANA, MERCADO, PADARIA, pagina, simularApi } from '../test/api'

let categorias: Categoria[]

beforeEach(() => {
  categorias = [MERCADO]
  iniciarSessao(ANA)
})

const dialogo = () => within(screen.getByRole('dialog'))
const irPara = (nome: string) => userEvent.click(screen.getByRole('link', { name: nome }))

/** Transações e regras seguem a categoria, como na API. */
function simular() {
  const atual = () => categorias.find(({ id }) => id === MERCADO.id)
  return simularApi({
    'GET /api/categorias': () => [200, categorias],
    'GET /api/transacoes': () => [200, pagina([{ ...PADARIA, categoria: atual() ?? null }])],
    'GET /api/regras': () => [200, atual() ? [{ id: 3, texto: 'padaria', prioridade: 100, categoria: atual() }] : []],
    'POST /api/categorias': ({ corpo }) => {
      const nova = { id: 8, ...(corpo as CategoriaRequest) }
      categorias = [...categorias, nova]
      return [201, nova]
    },
    'PUT /api/categorias/1': ({ corpo }) => {
      categorias = [{ id: 1, ...(corpo as CategoriaRequest) }]
      return [200, categorias[0]]
    },
    'DELETE /api/categorias/1': () => {
      categorias = []
      return [204]
    },
  })
}

/** Deixa transações e regras em cache antes de mexer na categoria. */
async function visitarTudo() {
  window.location.hash = '#/transacoes'
  render(<App />)
  await screen.findByRole('cell', { name: 'Mercado' })
  await irPara('Regras')
  await screen.findByText(/vai para Mercado/)
  await irPara('Categorias')
}

it('cria uma categoria e a mostra na lista', async () => {
  const api = simular()
  window.location.hash = '#/categorias'
  render(<App />)
  await userEvent.click(await screen.findByRole('button', { name: 'Nova categoria' }))
  await userEvent.type(dialogo().getByLabelText('Nome'), 'Transporte{Enter}')

  expect(await screen.findByText('Categoria criada.')).toBeInTheDocument()
  expect(screen.getByText('Transporte')).toBeInTheDocument()
  expect(api.enviados('POST /api/categorias').map(({ corpo }) => corpo)).toEqual([{ nome: 'Transporte' }])
})

it('mostra o nome repetido no diálogo, sem perder o que foi digitado', async () => {
  const api = simular()
  api.rotas['POST /api/categorias'] = () => [409, { detail: 'Já existe uma categoria com esse nome.' }]
  window.location.hash = '#/categorias'
  render(<App />)
  await userEvent.click(await screen.findByRole('button', { name: 'Nova categoria' }))
  await userEvent.type(dialogo().getByLabelText('Nome'), 'Mercado{Enter}')

  expect(await dialogo().findByRole('alert')).toHaveTextContent('Já existe uma categoria com esse nome.')
  expect(dialogo().getByLabelText('Nome')).toHaveValue('Mercado')
})

it('mostra o teto de 100 categorias com o texto da API', async () => {
  const api = simular()
  const detail = 'Você já tem 100 categorias, o máximo permitido. Exclua uma para criar outra.'
  api.rotas['POST /api/categorias'] = () => [409, { detail }]
  window.location.hash = '#/categorias'
  render(<App />)
  await userEvent.click(await screen.findByRole('button', { name: 'Nova categoria' }))
  await userEvent.type(dialogo().getByLabelText('Nome'), 'Transporte{Enter}')
  expect(await dialogo().findByRole('alert')).toHaveTextContent(detail)
})

it('renomear atualiza as transações e as regras já carregadas', async () => {
  const api = simular()
  await visitarTudo()
  await userEvent.click(await screen.findByRole('button', { name: 'Renomear Mercado' }))
  await userEvent.clear(dialogo().getByLabelText('Nome'))
  await userEvent.type(dialogo().getByLabelText('Nome'), 'Feira{Enter}')
  expect(await screen.findByText('Categoria renomeada.')).toBeInTheDocument()
  expect(api.enviados('PUT /api/categorias/1')[0]?.corpo).toEqual({ nome: 'Feira' })

  await irPara('Regras')
  expect(await screen.findByText(/vai para Feira/)).toBeInTheDocument()
  await irPara('Transações')
  expect(await screen.findByRole('cell', { name: 'Feira' })).toBeInTheDocument()
})

it('apagar pede confirmação e atualiza as transações e as regras já carregadas', async () => {
  const api = simular()
  await visitarTudo()
  await userEvent.click(await screen.findByRole('button', { name: 'Apagar Mercado' }))
  await userEvent.click(dialogo().getByRole('button', { name: 'Cancelar' }))
  expect(api.enviados('DELETE /api/categorias/1')).toHaveLength(0)

  await userEvent.click(screen.getByRole('button', { name: 'Apagar Mercado' }))
  await userEvent.click(dialogo().getByRole('button', { name: 'Apagar' }))
  expect(await screen.findByText('Categoria apagada.')).toBeInTheDocument()
  expect(screen.getByText('Nenhuma categoria')).toBeInTheDocument()

  await irPara('Regras')
  expect(await screen.findByText('Nenhuma regra ainda')).toBeInTheDocument()
  await irPara('Transações')
  expect(await screen.findByRole('cell', { name: 'Sem categoria' })).toBeInTheDocument()
})
