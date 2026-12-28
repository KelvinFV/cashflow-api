import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { respostaPresa, semRede, semResposta, simularApi } from '../test/api'
import { requisitar } from './cliente'
import { auth } from './recursos'

const CONFERIR = /pode ter sido gravada\. Confira a lista antes de tentar de novo/

it.each(['POST', 'PUT', 'DELETE'] as const)('pede para conferir a lista quando um %s fica sem resposta', async (metodo) => {
  const api = simularApi({ [`${metodo} /teste`]: semRede })
  await expect(requisitar(metodo, '/teste')).rejects.toThrow(CONFERIR)

  for (const status of [502, 503, 504]) {
    api.rotas[`${metodo} /teste`] = () => [status]
    await expect(requisitar(metodo, '/teste')).rejects.toThrow(CONFERIR)
  }

  // Ilegível: a API respondeu 200, mas o corpo se perdeu.
  api.rotas[`${metodo} /teste`] = () => [200]
  await expect(requisitar(metodo, '/teste')).rejects.toThrow(CONFERIR)
})

it('pede para conferir a lista quando o tempo da gravação acaba', async () => {
  vi.spyOn(AbortSignal, 'timeout').mockReturnValue(AbortSignal.abort())
  simularApi({ 'POST /teste': semRede, 'GET /teste': semRede })
  await expect(requisitar('POST', '/teste')).rejects.toThrow(CONFERIR)
  await expect(requisitar('GET', '/teste')).rejects.toThrow(/demorou demais/)
})

it('não fala em gravação quando nada pode ter sido gravado', async () => {
  simularApi({
    'GET /teste': semRede,
    'POST /api/auth/login': semRede,
    // O 503 da própria API garante que nada mudou.
    'POST /teste': () => [503, { detail: 'A operação foi cancelada, sem alterar nada.' }],
  })
  await expect(requisitar('GET', '/teste')).rejects.toThrow(/Não foi possível falar com o servidor/)
  await expect(auth.entrar({ email: 'ana@exemplo.com', senha: 'x' })).rejects.toThrow(/Não foi possível falar/)
  await expect(requisitar('POST', '/teste')).rejects.toThrow('A operação foi cancelada, sem alterar nada.')
})

it('recusa redirecionamentos', async () => {
  const presa = respostaPresa()
  simularApi({ 'GET /teste': () => presa.espera })
  const pedido = requisitar('GET', '/teste')
  expect(vi.mocked(fetch).mock.calls[0]?.[1]).toMatchObject({ redirect: 'error' })
  presa.liberar(200, {})
  await pedido
})

describe('fetch que falha sem explicar, com o navegador na internet', () => {
  beforeEach(() => {
    vi.useFakeTimers()
  })
  afterEach(() => {
    vi.useRealTimers()
  })
  const passar = (ms: number) => vi.advanceTimersByTimeAsync(ms)

  it('repete a consulta até o servidor responder', async () => {
    const api = simularApi({ 'GET /teste': semResposta })
    const consulta = requisitar('GET', '/teste')
    consulta.catch(() => {})
    await passar(12_000)
    expect(api.enviados('GET /teste')).toHaveLength(3)
    api.rotas['GET /teste'] = () => [200, { ok: true }]
    await passar(3000)
    await expect(consulta).resolves.toEqual({ ok: true })
  })

  it('repete também o POST que só consulta', async () => {
    const api = simularApi({ 'POST /teste': semResposta })
    const consulta = expect(requisitar('POST', '/teste', { soConsulta: true })).rejects.toThrow(/falar com o servidor/)
    await passar(60_000)
    await consulta
    expect(api.pedidos).toHaveLength(12)
  })

  it('desiste em 1 minuto com a mensagem de rede, no mesmo prazo do 502', async () => {
    const api = simularApi({ 'GET /teste': semResposta })
    const consulta = expect(requisitar('GET', '/teste')).rejects.toThrow(/Confira sua internet/)
    await passar(27_000)
    api.rotas['GET /teste'] = () => [502]
    await passar(10_000)
    api.rotas['GET /teste'] = semResposta
    await passar(23_000)
    await consulta
    await passar(120_000)
    expect(api.pedidos).toHaveLength(12)
  })

  it('sem internet, falha logo, mesmo no meio da espera', async () => {
    const api = simularApi({ 'GET /teste': semRede })
    await expect(requisitar('GET', '/teste')).rejects.toThrow(/Confira sua internet/)
    expect(api.pedidos).toHaveLength(1)

    vi.spyOn(navigator, 'onLine', 'get').mockReturnValue(true)
    api.rotas['GET /teste'] = semResposta
    const consulta = expect(requisitar('GET', '/teste')).rejects.toThrow(/Confira sua internet/)
    await passar(1000)
    api.rotas['GET /teste'] = semRede
    await passar(4000)
    await consulta
    expect(api.pedidos).toHaveLength(3)
  })

  it('cancelada na pausa, termina na hora e não repete', async () => {
    const api = simularApi({ 'GET /teste': semResposta })
    const controle = new AbortController()
    const consulta = expect(requisitar('GET', '/teste', { signal: controle.signal })).rejects.toMatchObject({
      name: 'AbortError',
    })
    await passar(1000)
    controle.abort()
    await consulta
    await passar(60_000)
    expect(api.pedidos).toHaveLength(1)
  })

  it.each(['POST', 'PUT', 'DELETE'] as const)('nunca repete um %s', async (metodo) => {
    const api = simularApi({ [`${metodo} /teste`]: semResposta })
    await expect(requisitar(metodo, '/teste')).rejects.toThrow(CONFERIR)
    await expect(requisitar(metodo, '/teste', { publica: true })).rejects.toThrow(/falar com o servidor/)
    await passar(120_000)
    expect(api.pedidos).toHaveLength(2)
  })
})
