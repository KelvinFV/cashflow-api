import { act, fireEvent, render, screen } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { App } from '../App'
import { ANA, semRede, semResposta, simularApi, type Resposta } from '../test/api'
import { auth } from './recursos'
import { estadoDaSessao } from './sessao'

const SAUDE = 'GET /api/saude'
const PEDIDO = { nome: 'Ana', email: 'ana@exemplo.com', senha: 'senha-ficticia' }

beforeEach(() => {
  vi.useFakeTimers()
})
afterEach(() => {
  vi.useRealTimers()
})
const passar = (ms: number) => act(() => vi.advanceTimersByTimeAsync(ms))

describe.each([
  ['login', 'POST /api/auth/login', () => auth.entrar(PEDIDO)],
  ['cadastro', 'POST /api/auth/cadastro', () => auth.cadastrar(PEDIDO)],
])('%s com o servidor dormindo', (_, rota, enviar) => {
  it.each<[string, () => Resposta | Promise<Resposta>]>([
    ['502', () => [502]],
    ['fetch que falha sem CORS', semResposta],
  ])('acorda antes (%s) e envia uma vez só', async (_caso, dormindo) => {
    const api = simularApi({ [SAUDE]: dormindo, [rota]: () => [200, ANA] })
    const entrada = enviar()
    entrada.catch(() => {})
    await passar(12_000)
    expect(api.enviados(rota)).toHaveLength(0)
    api.rotas[SAUDE] = () => [200, { status: 'ok' }]
    await passar(3000)
    await expect(entrada).resolves.toEqual(ANA)
    expect(api.enviados(rota)).toHaveLength(1)
  })

  it('desiste em 1 minuto, sem enviar', async () => {
    const api = simularApi({ [SAUDE]: () => [502], [rota]: () => [200, ANA] })
    const entrada = expect(enviar()).rejects.toThrow(/ainda está acordando/)
    await passar(60_000)
    await entrada
    expect(api.enviados(rota)).toHaveLength(0)
  })

  it('sem internet, falha logo', async () => {
    const api = simularApi({ [SAUDE]: semRede, [rota]: () => [200, ANA] })
    await expect(enviar()).rejects.toThrow(/Confira sua internet/)
    expect(api.pedidos).toHaveLength(1)
  })

  it('não chama /api/saude se a API respondeu há pouco, e volta a chamar depois de um tempo parada', async () => {
    const api = simularApi({ [SAUDE]: () => [200, { status: 'ok' }], [rota]: () => [401, { detail: 'Recusado.' }] })
    await expect(enviar()).rejects.toThrow('Recusado.')
    await expect(enviar()).rejects.toThrow('Recusado.')
    expect(api.enviados(SAUDE)).toHaveLength(1)
    await passar(6 * 60_000)
    await expect(enviar()).rejects.toThrow('Recusado.')
    expect(api.enviados(SAUDE)).toHaveLength(2)
  })

  it('o POST que ficou sem resposta não se repete, e a tentativa seguinte acorda o servidor de novo', async () => {
    const api = simularApi({ [SAUDE]: () => [200, { status: 'ok' }], [rota]: semResposta })
    await expect(enviar()).rejects.toThrow(/falar com o servidor/)
    await passar(60_000)
    expect(api.enviados(rota)).toHaveLength(1)
    api.rotas[rota] = () => [200, ANA]
    await expect(enviar()).resolves.toEqual(ANA)
    expect(api.enviados(SAUDE)).toHaveLength(2)
  })
})

it('na tela Entrar, mostra o aviso durante a espera e entra quando o servidor acorda', async () => {
  window.location.hash = '#/entrar'
  const api = simularApi({ [SAUDE]: () => [502], 'POST /api/auth/login': () => [200, ANA] })
  render(<App />)
  await passar(0)
  fireEvent.change(screen.getByLabelText('E-mail'), { target: { value: 'ana@exemplo.com' } })
  fireEvent.change(screen.getByLabelText('Senha'), { target: { value: 'x' } })
  fireEvent.click(screen.getByRole('button', { name: 'Entrar' }))
  await passar(4000)
  expect(screen.getByText(/Acordando o servidor/)).toBeInTheDocument()
  expect(screen.getByRole('button', { name: 'Entrando…' })).toBeDisabled()
  expect(screen.queryByRole('alert')).not.toBeInTheDocument()

  api.rotas[SAUDE] = () => [200, { status: 'ok' }]
  await passar(5000)
  expect(estadoDaSessao().sessao).toEqual(ANA)
  expect(api.enviados('POST /api/auth/login')).toHaveLength(1)
})
