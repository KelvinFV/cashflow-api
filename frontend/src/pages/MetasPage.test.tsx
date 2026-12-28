import { render, screen, within } from '@testing-library/react'
import userEvent from '../test/usuario'
import { beforeEach, expect, it } from 'vitest'
import { iniciarSessao } from '../api/sessao'
import type { Meta, MetaRequest } from '../api/tipos'
import { App } from '../App'
import { ANA, meta, simularApi } from '../test/api'

let lista: Meta[]

beforeEach(() => {
  lista = [meta()]
  iniciarSessao(ANA)
  window.location.hash = '#/metas'
})

const dialogo = () => within(screen.getByRole('dialog'))
const clicar = async (name: string) => userEvent.click(await screen.findByRole('button', { name }))

function simular() {
  return simularApi({
    'GET /api/metas': () => [200, lista],
    'GET /api/metas/1': () => [200, lista[0]],
    'POST /api/metas': ({ corpo }) => {
      const nova = meta({ ...(corpo as MetaRequest), id: 2, percentual: 0 })
      lista = [...lista, nova]
      return [201, nova]
    },
    'PUT /api/metas/1': ({ corpo }) => {
      lista = [meta({ ...(corpo as MetaRequest), percentual: 100, situacao: 'CONCLUIDA' })]
      return [200, lista[0]]
    },
    'DELETE /api/metas/1': () => {
      lista = []
      return [204]
    },
  })
}

it('mostra progresso, quanto falta, prazo e situação', async () => {
  simular()
  render(<App />)
  const item = (await screen.findByText('Viagem')).closest('li')
  expect(item).toHaveTextContent(/Em andamento.*1\.250,00 de.*5\.000,00 \(25%\).*Falta.*3\.750,00.*Prazo: 30\/06\/2027/)
})

it('cria uma meta sem nada guardado', async () => {
  const api = simular()
  render(<App />)
  await clicar('Nova meta')
  await userEvent.type(dialogo().getByLabelText('Nome'), 'Reserva')
  await userEvent.type(dialogo().getByLabelText('Quanto quer juntar'), '10.000')
  await userEvent.click(dialogo().getByRole('button', { name: 'Criar meta' }))
  expect(dialogo().getByLabelText('Prazo')).toHaveAccessibleDescription('Informe o prazo.')
  await userEvent.type(dialogo().getByLabelText('Prazo'), '2027-12-31')
  await userEvent.click(dialogo().getByRole('button', { name: 'Criar meta' }))

  expect(await screen.findByText('Meta criada.')).toBeInTheDocument()
  expect(api.enviados('POST /api/metas').map(({ corpo }) => corpo)).toEqual([
    { nome: 'Reserva', valorAlvoCentavos: 1_000_000, valorGuardadoCentavos: 0, prazo: '2027-12-31' },
  ])
})

it('mostra no prazo a recusa da API', async () => {
  const api = simular()
  api.rotas['POST /api/metas'] = () => [
    400,
    { detail: 'Inválido.', erros: [{ campo: 'prazo', mensagem: 'O prazo já passou.' }] },
  ]
  render(<App />)
  await clicar('Nova meta')
  await userEvent.type(dialogo().getByLabelText('Nome'), 'Reserva')
  await userEvent.type(dialogo().getByLabelText('Quanto quer juntar'), '10')
  await userEvent.type(dialogo().getByLabelText('Prazo'), '2020-01-01{Enter}')
  expect(await dialogo().findByText('O prazo já passou.')).toBeInTheDocument()
  expect(dialogo().getByLabelText('Prazo')).toHaveFocus()
})

it('atualiza o guardado digitando por cima, sem desfazer o que outra aba mudou', async () => {
  const api = simular()
  render(<App />)
  await clicar('Atualizar valor guardado em Viagem')
  expect(dialogo().getByLabelText('Total guardado até agora')).toHaveFocus()
  lista = [meta({ nome: 'Viagem longa' })]
  await userEvent.keyboard('5000{Enter}')

  expect(await screen.findByText('Meta Viagem longa concluída.')).toBeInTheDocument()
  expect(api.enviados('PUT /api/metas/1')[0]?.corpo).toEqual({
    nome: 'Viagem longa',
    valorAlvoCentavos: 500_000,
    valorGuardadoCentavos: 500_000,
    prazo: '2027-06-30',
  })
  expect(screen.getByText('Concluída')).toBeInTheDocument()
})

it('edita e apaga', async () => {
  const api = simular()
  render(<App />)
  await clicar('Editar Viagem')
  await userEvent.type(dialogo().getByLabelText('Nome'), ' de férias{Enter}')
  expect(await screen.findByText('Meta alterada.')).toBeInTheDocument()
  expect(api.enviados('PUT /api/metas/1')[0]?.corpo).toMatchObject({ nome: 'Viagem de férias', prazo: '2027-06-30' })

  await clicar('Apagar Viagem de férias')
  await userEvent.click(dialogo().getByRole('button', { name: 'Apagar' }))
  expect(await screen.findByText('Meta apagada.')).toBeInTheDocument()
  expect(screen.getByText('Nenhuma meta ainda')).toBeInTheDocument()
})
