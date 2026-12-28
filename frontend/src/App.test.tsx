import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from './test/usuario'
import { beforeEach, expect, it, vi } from 'vitest'
import { queryClient } from './api/queryClient'
import { iniciarSessao } from './api/sessao'
import type { Transacao } from './api/tipos'
import { App } from './App'

const SESSAO = { token: 'token-a', expiraEm: '2030-01-01T00:00:00Z', usuario: { id: 1, nome: 'Ana', email: 'ana@exemplo.com', visitante: false } }
const MERCADO = { id: 1, nome: 'Mercado' }
const LAZER = { id: 2, nome: 'Lazer' }
const PADARIA: Transacao = {
  id: 9,
  data: '2026-01-10',
  descricao: 'Padaria',
  valorCentavos: -2590,
  conta: { id: 5, nome: 'Banco' },
  categoria: MERCADO,
  categoriaManual: false,
}

type Resposta = [status: number, corpo?: unknown]
let rotas: Record<string, (corpo: unknown, url: URL) => Resposta | Promise<Resposta>>
const pedidos: { rota: string; url: URL; corpo: unknown; autorizacao: string | null }[] = []

function pagina(itens: Transacao[]) {
  return { itens, pagina: 0, tamanho: 20, totalItens: itens.length, totalPaginas: itens.length ? 1 : 0 }
}

function enviados(rota: string) {
  return pedidos.filter((pedido) => pedido.rota === rota)
}

beforeEach(() => {
  window.location.hash = '#/transacoes'
  pedidos.length = 0
  rotas = {
    'GET /api/contas': () => [200, [{ id: 5, nome: 'Banco', tipo: 'CORRENTE', criadoEm: '2026-01-01T00:00:00Z' }]],
    'GET /api/categorias': () => [200, [LAZER, MERCADO]],
    'GET /api/regras': () => [200, []],
    'GET /api/transacoes': () => [200, pagina([PADARIA])],
  }
  vi.spyOn(globalThis, 'fetch').mockImplementation(async (entrada, opcoes) => {
    const url = new URL(String(entrada))
    const rota = `${opcoes?.method} ${url.pathname}`
    const corpo: unknown = typeof opcoes?.body === 'string' ? JSON.parse(opcoes.body) : undefined
    pedidos.push({ rota, url, corpo, autorizacao: new Headers(opcoes?.headers).get('Authorization') })
    const [status, resposta] = (await rotas[rota]?.(corpo, url)) ?? [404, { detail: 'Recurso não encontrado.' }]
    return new Response(status === 204 ? null : JSON.stringify(resposta), { status })
  })
})

it('entra sem enviar Authorization, cai no Painel e mostra a lista', async () => {
  rotas['POST /api/auth/login'] = () => [200, SESSAO]
  render(<App />)
  await userEvent.type(await screen.findByLabelText('E-mail'), 'ana@exemplo.com')
  await userEvent.type(screen.getByLabelText('Senha'), 'senha-ficticia{Enter}')

  expect(await screen.findByRole('heading', { level: 1, name: 'Painel' })).toBeInTheDocument()
  await userEvent.click(screen.getByRole('link', { name: 'Transações' }))
  expect(await screen.findByText('Padaria')).toBeInTheDocument()
  expect(enviados('POST /api/auth/login')).toHaveLength(1)
  expect(enviados('POST /api/auth/login')[0]?.autorizacao).toBeNull()
  expect(enviados('GET /api/transacoes')[0]?.autorizacao).toBe('Bearer token-a')
})

it('mostra o erro da API ao lado do campo no cadastro', async () => {
  rotas['POST /api/auth/cadastro'] = () => [
    400,
    { detail: 'Um ou mais campos são inválidos.', erros: [{ campo: 'senha', mensagem: 'A senha precisa ter no mínimo 8 caracteres.' }] },
  ]
  window.location.hash = '#/cadastro'
  render(<App />)
  await userEvent.type(await screen.findByLabelText('Nome'), 'Ana')
  await userEvent.type(screen.getByLabelText('E-mail'), 'ana@exemplo.com')
  await userEvent.type(screen.getByLabelText('Senha'), 'curta{Enter}')

  await waitFor(() => expect(screen.getByLabelText('Senha')).toHaveAccessibleDescription(/no mínimo 8 caracteres/))
  expect(screen.getByLabelText('Senha')).toHaveFocus()
})

it('volta ao login e esvazia o cache quando a API recusa o token', async () => {
  iniciarSessao(SESSAO)
  rotas['GET /api/transacoes'] = () => [401, { detail: 'Token ausente, inválido ou expirado.' }]
  render(<App />)

  expect(await screen.findByText(/Sua sessão expirou/)).toBeInTheDocument()
  expect(sessionStorage).toHaveLength(0)
  expect(queryClient.getQueryCache().getAll()).toHaveLength(0)
})

it('lança uma despesa em centavos negativos, sem envio duplo', async () => {
  iniciarSessao(SESSAO)
  let liberar = () => {}
  rotas['POST /api/transacoes'] = () => new Promise((resolver) => (liberar = () => resolver([201, PADARIA])))
  render(<App />)
  await screen.findByText('Padaria')
  await userEvent.click(screen.getByRole('button', { name: 'Lançar transação' }))
  const dialogo = within(screen.getByRole('dialog'))
  await userEvent.type(dialogo.getByLabelText('Valor em reais'), '1.234,56')
  await userEvent.type(dialogo.getByLabelText('Descrição'), 'Padaria')
  await userEvent.dblClick(dialogo.getByRole('button', { name: 'Lançar' }))

  expect(enviados('POST /api/transacoes')).toHaveLength(1)
  expect(enviados('POST /api/transacoes')[0]?.corpo).toMatchObject({ valorCentavos: -123456, contaId: 5, categoriaId: null })
  liberar()
  expect(await screen.findByText('Despesa lançada em Mercado.')).toBeInTheDocument()
  expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
})

it('mantém a categoria ao editar só a descrição, sem oferecer regra', async () => {
  iniciarSessao(SESSAO)
  rotas['GET /api/transacoes/9'] = () => [200, PADARIA]
  rotas['PUT /api/transacoes/9'] = () => [200, { ...PADARIA, descricao: 'Padaria nova' }]
  render(<App />)
  await userEvent.click(await screen.findByRole('button', { name: 'Editar Padaria' }))
  await userEvent.type(within(screen.getByRole('dialog')).getByLabelText('Descrição'), ' nova{Enter}')

  expect(await screen.findByText('Transação alterada.')).toBeInTheDocument()
  expect(enviados('PUT /api/transacoes/9')[0]?.corpo).toEqual({ descricao: 'Padaria nova', categoriaId: 1 })
  expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
})

it('oferece a regra ao trocar a categoria e não a cria de novo se só a reaplicação falhar', async () => {
  iniciarSessao(SESSAO)
  rotas['PUT /api/transacoes/9'] = () => [200, { ...PADARIA, categoria: LAZER }]
  rotas['POST /api/regras'] = () => [201, { id: 3, texto: 'Padaria', prioridade: 100, categoria: LAZER }]
  rotas['POST /api/regras/reaplicar'] = () => [409, { detail: 'Já existe uma reaplicação de regras em andamento.' }]
  render(<App />)
  await userEvent.click(await screen.findByRole('button', { name: 'Editar Padaria' }))
  await userEvent.selectOptions(within(screen.getByRole('dialog')).getByLabelText('Categoria'), 'Lazer')
  await userEvent.click(screen.getByRole('button', { name: 'Salvar' }))

  expect(await screen.findByLabelText('Quando a descrição contém')).toHaveValue('Padaria')
  await userEvent.click(screen.getByRole('checkbox'))
  await userEvent.click(screen.getByRole('button', { name: 'Criar regra' }))
  expect(await screen.findByText(/reaplicação de regras em andamento/)).toBeInTheDocument()

  rotas['POST /api/regras/reaplicar'] = () => [200, { analisadas: 12, alteradas: 1 }]
  await userEvent.click(screen.getByRole('button', { name: 'Reaplicar de novo' }))
  expect(await screen.findByText('Regra criada. 12 transações analisadas, 1 alterada.')).toBeInTheDocument()
  expect(enviados('POST /api/regras').map(({ corpo }) => corpo)).toEqual([
    { texto: 'Padaria', categoriaId: 2, prioridade: 100 },
  ])
})

it('volta à primeira página quando o filtro muda', async () => {
  iniciarSessao(SESSAO)
  rotas['GET /api/transacoes'] = (_, url) => [
    200,
    { ...pagina([PADARIA]), pagina: Number(url.searchParams.get('pagina')), totalItens: 45, totalPaginas: 3 },
  ]
  render(<App />)
  await userEvent.click(await screen.findByRole('button', { name: 'Próxima' }))
  await screen.findByText(/página 2 de 3/)
  await userEvent.selectOptions(screen.getByLabelText('Categoria'), 'Sem categoria')

  await waitFor(() => expect(pedidos.at(-1)?.url.search).toBe('?semCategoria=true&pagina=0&tamanho=20'))
  expect(await screen.findByText(/página 1 de 3/)).toBeInTheDocument()
})
