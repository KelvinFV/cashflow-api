import { act, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '../test/usuario'
import { beforeEach, expect, it } from 'vitest'
import { queryClient } from '../api/queryClient'
import { iniciarSessao } from '../api/sessao'
import type { Regra, RegraRequest } from '../api/tipos'
import { App } from '../App'
import { ANA, LAZER, MERCADO, PADARIA, pagina, respostaPresa, simularApi } from '../test/api'
import { respirar } from '../test/importacao'

const REGRA: Regra = { id: 3, texto: 'padaria', prioridade: 100, categoria: MERCADO }
let regras: Regra[]

beforeEach(() => {
  regras = [REGRA]
  iniciarSessao(ANA)
  window.location.hash = '#/regras'
})

const dialogo = () => within(screen.getByRole('dialog'))
const REAPLICAR = { name: 'Reaplicar às transações antigas' }

function simular() {
  const gravar = (id: number, corpo: unknown): Regra => {
    const { texto, prioridade, categoriaId } = corpo as RegraRequest
    return { id, texto, prioridade: prioridade ?? 0, categoria: categoriaId === LAZER.id ? LAZER : MERCADO }
  }
  return simularApi({
    'GET /api/regras': () => [200, regras],
    'POST /api/regras': ({ corpo }) => {
      regras = [...regras, gravar(4, corpo)]
      return [201, regras.at(-1)]
    },
    'PUT /api/regras/3': ({ corpo }) => {
      regras = [gravar(3, corpo)]
      return [200, regras[0]]
    },
    'DELETE /api/regras/3': () => {
      regras = []
      return [204]
    },
  })
}

async function abrirNovaRegra() {
  render(<App />)
  await screen.findByText('“padaria”')
  await waitFor(() => expect(screen.getByRole('button', { name: 'Nova regra' })).toBeEnabled())
  await userEvent.click(screen.getByRole('button', { name: 'Nova regra' }))
}

it('cria uma regra e a mostra na lista', async () => {
  const api = simular()
  await abrirNovaRegra()
  await userEvent.type(dialogo().getByLabelText('Quando a descrição contém'), 'cinema')
  await userEvent.selectOptions(dialogo().getByLabelText('Usar a categoria'), 'Lazer')
  await userEvent.clear(dialogo().getByLabelText('Prioridade'))
  await userEvent.type(dialogo().getByLabelText('Prioridade'), '0{Enter}')

  expect(await screen.findByText('Regra criada.')).toBeInTheDocument()
  expect(screen.getByText('“cinema”').closest('li')).toHaveTextContent('vai para Lazer, prioridade 0')
  expect(api.enviados('POST /api/regras').map(({ corpo }) => corpo)).toEqual([
    { texto: 'cinema', categoriaId: 2, prioridade: 0 },
  ])
  expect(api.enviados('POST /api/regras/reaplicar')).toHaveLength(0)
})

it('mantém a lista já carregada, com um aviso só, quando tudo falha ao atualizar', async () => {
  const api = simular()
  render(<App />)
  await screen.findByText('“padaria”')
  await waitFor(() => expect(screen.getByRole('button', { name: 'Nova regra' })).toBeEnabled())
  const { ...noAr } = api.rotas
  for (const rota of Object.keys(noAr)) api.rotas[rota] = () => [403, { detail: 'Recusado.' }]
  await act(() => queryClient.invalidateQueries())
  await screen.findAllByRole('alert')
  await act(respirar)

  expect(screen.getAllByRole('alert')).toHaveLength(1)
  expect(screen.getByRole('alert')).toHaveTextContent('Recusado.')
  expect(screen.getByText('“padaria”')).toBeInTheDocument()

  Object.assign(api.rotas, noAr)
  await userEvent.click(screen.getByRole('button', { name: 'Tentar de novo' }))
  await waitFor(() => expect(screen.queryByRole('alert')).not.toBeInTheDocument())
  expect(screen.getByText('“padaria”')).toBeInTheDocument()
})

it('exige o texto e a categoria', async () => {
  const api = simular()
  await abrirNovaRegra()
  await userEvent.click(dialogo().getByRole('button', { name: 'Criar regra' }))

  expect(dialogo().getByLabelText('Quando a descrição contém')).toBeInvalid()
  expect(dialogo().getByLabelText('Usar a categoria')).toHaveAccessibleDescription('Informe a categoria.')
  expect(api.enviados('POST /api/regras')).toHaveLength(0)
})

it('edita a regra', async () => {
  const api = simular()
  render(<App />)
  const editar = await screen.findByRole('button', { name: 'Editar regra padaria' })
  await waitFor(() => expect(editar).toBeEnabled())
  await userEvent.click(editar)
  await userEvent.type(dialogo().getByLabelText('Quando a descrição contém'), ' central{Enter}')

  expect(await screen.findByText('Regra alterada.')).toBeInTheDocument()
  expect(screen.getByText('“padaria central”')).toBeInTheDocument()
  expect(api.enviados('PUT /api/regras/3').map(({ corpo }) => corpo)).toEqual([
    { texto: 'padaria central', categoriaId: 1, prioridade: 100 },
  ])
})

it('apaga a regra só depois da confirmação', async () => {
  const api = simular()
  render(<App />)
  await userEvent.click(await screen.findByRole('button', { name: 'Apagar regra padaria' }))
  await userEvent.click(dialogo().getByRole('button', { name: 'Cancelar' }))
  expect(api.enviados('DELETE /api/regras/3')).toHaveLength(0)

  await userEvent.click(screen.getByRole('button', { name: 'Apagar regra padaria' }))
  await userEvent.click(dialogo().getByRole('button', { name: 'Apagar' }))
  expect(await screen.findByText('Regra apagada.')).toBeInTheDocument()
  expect(screen.getByText('Nenhuma regra ainda')).toBeInTheDocument()
})

it.each(['', '-1', '1,5', '10000', 'abc'])('recusa a prioridade "%s" sem chamar a API', async (prioridade) => {
  const api = simular()
  await abrirNovaRegra()
  await userEvent.type(dialogo().getByLabelText('Quando a descrição contém'), 'cinema')
  await userEvent.selectOptions(dialogo().getByLabelText('Usar a categoria'), 'Lazer')
  const campo = dialogo().getByLabelText('Prioridade')
  await userEvent.clear(campo)
  if (prioridade) await userEvent.type(campo, prioridade)
  await userEvent.click(dialogo().getByRole('button', { name: 'Criar regra' }))

  expect(campo).toHaveAccessibleDescription(/número inteiro entre 0 e 9999/)
  expect(campo).toHaveFocus()
  expect(api.enviados('POST /api/regras')).toHaveLength(0)
})

it('mostra o resultado da reaplicação e atualiza as transações já carregadas', async () => {
  let categoria = MERCADO
  const api = simular()
  api.rotas['GET /api/transacoes'] = () => [200, pagina([{ ...PADARIA, categoria }])]
  api.rotas['POST /api/regras/reaplicar'] = () => {
    categoria = LAZER
    return [200, { analisadas: 1234, alteradas: 1 }]
  }
  window.location.hash = '#/transacoes'
  render(<App />)
  await screen.findByRole('cell', { name: 'Mercado' })
  await userEvent.click(screen.getByRole('link', { name: 'Regras' }))
  await userEvent.click(await screen.findByRole('button', REAPLICAR))

  expect(await screen.findByText('1.234 transações analisadas, 1 alterada.')).toBeInTheDocument()
  await userEvent.click(screen.getByRole('link', { name: 'Transações' }))
  expect(await screen.findByRole('cell', { name: 'Lazer' })).toBeInTheDocument()
})

it.each([
  [409, 'Já existe uma reaplicação de regras em andamento.'],
  [503, 'A reaplicação demorou demais. Tente de novo em instantes.'],
])('mostra o erro %i da reaplicação e permite repetir', async (status, detail) => {
  const api = simular()
  api.rotas['POST /api/regras/reaplicar'] = () => [status, { detail }]
  render(<App />)
  await userEvent.click(await screen.findByRole('button', REAPLICAR))
  expect(await screen.findByRole('alert')).toHaveTextContent(detail)
  // Um POST nunca se repete sozinho.
  expect(api.enviados('POST /api/regras/reaplicar')).toHaveLength(1)

  api.rotas['POST /api/regras/reaplicar'] = () => [200, { analisadas: 2, alteradas: 0 }]
  await userEvent.click(await screen.findByRole('button', REAPLICAR))
  expect(await screen.findByText('2 transações analisadas, 0 alteradas.')).toBeInTheDocument()
  expect(screen.queryByRole('alert')).not.toBeInTheDocument()
})

it.each(['Nova regra', 'Editar regra padaria', 'Apagar regra padaria'])(
  'tira o erro antigo da reaplicação ao clicar em "%s"',
  async (nome) => {
    const api = simular()
    api.rotas['POST /api/regras/reaplicar'] = () => [409, { detail: 'Já existe uma reaplicação.' }]
    render(<App />)
    await userEvent.click(await screen.findByRole('button', REAPLICAR))
    await screen.findByText('Já existe uma reaplicação.')

    await userEvent.click(screen.getByRole('button', { name: nome }))
    expect(screen.getByRole('dialog')).toBeInTheDocument()
    expect(screen.queryByText('Já existe uma reaplicação.')).not.toBeInTheDocument()
  },
)

it('não perde o resultado da reaplicação ao abrir um diálogo durante ela', async () => {
  const api = simular()
  const presa = respostaPresa()
  api.rotas['POST /api/regras/reaplicar'] = () => presa.espera
  render(<App />)
  await userEvent.click(await screen.findByRole('button', REAPLICAR))
  await userEvent.click(screen.getByRole('button', { name: 'Apagar regra padaria' }))

  presa.liberar(200, { analisadas: 2, alteradas: 1 })
  expect(await screen.findByText('2 transações analisadas, 1 alterada.')).toBeInTheDocument()
})

it('tira do seletor a categoria apagada em outra aba, mesmo a que a regra usava', async () => {
  const api = simular()
  api.rotas['PUT /api/regras/3'] = () => {
    api.rotas['GET /api/categorias'] = () => [200, [LAZER]]
    return [404, { detail: 'Categoria não encontrada.' }]
  }
  render(<App />)
  const editar = await screen.findByRole('button', { name: 'Editar regra padaria' })
  await waitFor(() => expect(editar).toBeEnabled())
  await userEvent.click(editar)
  await userEvent.click(dialogo().getByRole('button', { name: 'Salvar' }))

  expect(await dialogo().findByRole('alert')).toHaveTextContent('Categoria não encontrada.')
  await waitFor(() => expect(dialogo().queryByRole('option', { name: 'Mercado' })).not.toBeInTheDocument())
  // Sem escolher outra, nada é enviado.
  await userEvent.click(dialogo().getByRole('button', { name: 'Salvar' }))
  expect(dialogo().getByLabelText('Usar a categoria')).toHaveAccessibleDescription('Informe a categoria.')
  expect(api.enviados('PUT /api/regras/3')).toHaveLength(1)
})

it('orienta a criar uma categoria antes da primeira regra', async () => {
  const api = simular()
  regras = []
  api.rotas['GET /api/categorias'] = () => [200, []]
  render(<App />)

  expect(await screen.findByRole('link', { name: 'Crie uma categoria' })).toHaveAttribute('href', '#/categorias')
  expect(screen.getByRole('button', { name: 'Nova regra' })).toBeDisabled()
})
