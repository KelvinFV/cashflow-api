import { expect, it, vi } from 'vitest'
import { respostaPresa, simularApi } from '../test/api'
import { requisitar } from './cliente'
import { auth } from './recursos'

const CONFERIR = /pode ter sido gravada\. Confira a lista antes de tentar de novo/
const semRede = () => Promise.reject(new TypeError('Failed to fetch'))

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
