import { act, render, screen, waitFor } from '@testing-library/react'
import userEvent from '../test/usuario'
import { beforeEach, describe, expect, it } from 'vitest'
import { App } from '../App'
import { ANA, BIA, PADARIA, pagina, respostaPresa, simularApi } from '../test/api'
import { auth } from './recursos'
import { estadoDaSessao, iniciarSessao } from './sessao'

const CINEMA = { ...PADARIA, id: 20, descricao: 'Cinema da Bia' }

beforeEach(() => {
  window.location.hash = '#/transacoes'
})

/** Quem entra cai no Painel; estes testes olham as transações. */
async function entrarComoBia() {
  await userEvent.type(await screen.findByLabelText('E-mail'), 'bia@exemplo.com')
  await userEvent.type(screen.getByLabelText('Senha'), 'senha-ficticia{Enter}')
  expect(await screen.findByText('Bia')).toBeInTheDocument()
  await userEvent.click(screen.getByRole('link', { name: 'Transações' }))
}

it('não mostra dados do usuário anterior depois de sair e entrar com outro', async () => {
  const daBia = respostaPresa()
  const api = simularApi({
    'POST /api/auth/login': () => [200, BIA],
    'GET /api/transacoes': ({ autorizacao }) =>
      autorizacao === 'Bearer token-a' ? [200, pagina([PADARIA])] : daBia.espera,
  })
  iniciarSessao(ANA)
  render(<App />)
  await screen.findByText('Padaria')
  await userEvent.click(screen.getByRole('button', { name: 'Sair' }))
  expect(await screen.findByRole('heading', { name: 'Entrar' })).toBeInTheDocument()
  expect(screen.queryByText(/sessão expirou/)).not.toBeInTheDocument()
  expect(sessionStorage).toHaveLength(0)

  await entrarComoBia()
  // A resposta da Bia ainda não chegou: nada da Ana pode aparecer no lugar.
  expect(screen.queryByText('Padaria')).not.toBeInTheDocument()
  expect(screen.queryByText('Ana')).not.toBeInTheDocument()

  daBia.liberar(200, pagina([CINEMA]))
  expect(await screen.findByText('Cinema da Bia')).toBeInTheDocument()
  expect(screen.queryByText('Padaria')).not.toBeInTheDocument()
  expect(api.enviados('GET /api/transacoes').at(-1)?.autorizacao).toBe('Bearer token-b')
})

it.each([
  ['401', 401, { detail: 'Token ausente, inválido ou expirado.' }],
  ['200', 200, pagina([PADARIA])],
])('ignora um %s atrasado do token antigo', async (_, status, corpo) => {
  const daAna = respostaPresa()
  const api = simularApi({
    'POST /api/auth/login': () => [200, BIA],
    'GET /api/transacoes': ({ autorizacao }) =>
      autorizacao === 'Bearer token-a' ? daAna.espera : [200, pagina([CINEMA])],
  })
  iniciarSessao(ANA)
  render(<App />)
  await waitFor(() => expect(api.enviados('GET /api/transacoes')).toHaveLength(1))
  await userEvent.click(screen.getByRole('button', { name: 'Sair' }))
  await entrarComoBia()
  await screen.findByText('Cinema da Bia')

  await act(async () => {
    daAna.liberar(status, corpo)
    await new Promise((resolver) => setTimeout(resolver, 20))
  })
  expect(estadoDaSessao().sessao?.token).toBe('token-b')
  expect(screen.getByText('Cinema da Bia')).toBeInTheDocument()
  expect(screen.queryByText('Padaria')).not.toBeInTheDocument()
})

it('mostra a senha errada no login sem dizer que a sessão expirou', async () => {
  simularApi({ 'POST /api/auth/login': () => [401, { detail: 'E-mail ou senha inválidos.' }] })
  render(<App />)
  await userEvent.type(await screen.findByLabelText('E-mail'), 'ana@exemplo.com')
  await userEvent.type(screen.getByLabelText('Senha'), 'errada{Enter}')

  expect(await screen.findByRole('alert')).toHaveTextContent('E-mail ou senha inválidos.')
  expect(screen.queryByText(/sessão expirou/)).not.toBeInTheDocument()
})

describe('outras abas', () => {
  /** Outro BroadcastChannel faz o papel da outra aba. */
  async function comOutraAba(teste: (outra: BroadcastChannel, recebidas: unknown[]) => Promise<void>) {
    const outra = new BroadcastChannel('cashflow.sessao')
    const recebidas: unknown[] = []
    outra.onmessage = ({ data }) => recebidas.push(data)
    try {
      await teste(outra, recebidas)
    } finally {
      outra.close()
    }
  }
  const entregar = () => act(() => new Promise((resolver) => setTimeout(resolver, 50)))

  it('sair avisa as outras abas sem enviar o token', () =>
    comOutraAba(async (_, recebidas) => {
      simularApi()
      iniciarSessao(ANA)
      render(<App />)
      await userEvent.click(await screen.findByRole('button', { name: 'Sair' }))

      await waitFor(() => expect(recebidas).toEqual([ANA.usuario.id]))
    }))

  it('sai quando o mesmo usuário sai em outra aba', () =>
    comOutraAba(async (outra, recebidas) => {
      simularApi()
      iniciarSessao(ANA)
      render(<App />)
      await screen.findByText('Padaria')
      outra.postMessage(ANA.usuario.id)

      expect(await screen.findByRole('heading', { name: 'Entrar' })).toBeInTheDocument()
      expect(sessionStorage).toHaveLength(0)
      await entregar()
      // Quem só recebeu o aviso não o repassa.
      expect(recebidas).toEqual([])
    }))

  it('não derruba outro usuário', () =>
    comOutraAba(async (outra) => {
      iniciarSessao(BIA)
      outra.postMessage(ANA.usuario.id)
      await entregar()
      expect(estadoDaSessao().sessao?.token).toBe('token-b')
    }))
})

// Pela tela não dá para chegar aqui com sessão; o teste garante que o cliente não depende disso.
it.each([
  ['login', () => auth.entrar({ email: 'bia@exemplo.com', senha: 'x' })],
  ['cadastro', () => auth.cadastrar({ nome: 'Bia', email: 'bia@exemplo.com', senha: 'x' })],
])('não envia o token no %s nem encerra a sessão com o 401 dele', async (nome, enviar) => {
  const api = simularApi({ [`POST /api/auth/${nome}`]: () => [401, { detail: 'Recusado.' }] })
  iniciarSessao(ANA)

  await expect(enviar()).rejects.toThrow('Recusado.')
  // O primeiro só acorda o servidor.
  expect(api.pedidos.map(({ rota, autorizacao }) => [rota, autorizacao])).toEqual([
    ['GET /api/saude', null],
    [`POST /api/auth/${nome}`, null],
  ])
  expect(estadoDaSessao().sessao?.token).toBe('token-a')
})
