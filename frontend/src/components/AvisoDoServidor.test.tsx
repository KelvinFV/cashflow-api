import { act, render, screen, within } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { App } from '../App'
import { requisitar } from '../api/cliente'
import { iniciarSessao } from '../api/sessao'
import { ANA, respostaPresa, semResposta, simularApi } from '../test/api'
import { regras } from '../api/recursos'
import { AvisoDoServidor } from './AvisoDoServidor'
import { Dialogo } from './Dialogo'

const AVISO = /Acordando o servidor/

beforeEach(() => {
  vi.useFakeTimers()
})

afterEach(() => {
  vi.useRealTimers()
})

const passar = (ms: number) => act(() => vi.advanceTimersByTimeAsync(ms))

/** Uma requisição que responde quando o teste mandar. O erro é ignorado: aqui só importa o aviso. */
function pedir(api: ReturnType<typeof simularApi>) {
  const presa = respostaPresa()
  api.rotas['GET /teste'] = () => presa.espera
  void requisitar('GET', '/teste').catch(() => {})
  return async (status: number) => {
    presa.liberar(status, {})
    await passar(0)
  }
}

it('aparece só depois de 3 segundos e some quando a API responde', async () => {
  const api = simularApi()
  render(<AvisoDoServidor />)
  const responder = pedir(api)

  await passar(2999)
  expect(screen.queryByText(AVISO)).not.toBeInTheDocument()
  await passar(1)
  expect(screen.getByText(AVISO)).toBeInTheDocument()

  await responder(200)
  expect(screen.queryByText(AVISO)).not.toBeInTheDocument()
})

it.each([200, 401, 500])('não aparece se a API respondeu %i há pouco', async (status) => {
  const api = simularApi()
  render(<AvisoDoServidor />)
  await pedir(api)(status)

  pedir(api)
  await passar(10_000)
  expect(screen.queryByText(AVISO)).not.toBeInTheDocument()
})

it('volta a aparecer quando a API demora depois de um tempo parada', async () => {
  const api = simularApi()
  render(<AvisoDoServidor />)
  await pedir(api)(200)
  await passar(6 * 60_000)

  const responder = pedir(api)
  await passar(2999)
  expect(screen.queryByText(AVISO)).not.toBeInTheDocument()
  await passar(1)
  expect(screen.getByText(AVISO)).toBeInTheDocument()
  await responder(200)
  expect(screen.queryByText(AVISO)).not.toBeInTheDocument()
})

it.each([502, 503, 504])('com um %i da hospedagem, aparece na hora e repete a consulta até a API responder', async (status) => {
  const api = simularApi({ 'GET /teste': () => [status] })
  render(<AvisoDoServidor />)
  const consulta = requisitar('GET', '/teste')
  await passar(0)
  expect(screen.getByText(AVISO)).toBeInTheDocument()

  await passar(12_000)
  expect(api.enviados('GET /teste')).toHaveLength(3)
  expect(screen.getByText(AVISO)).toBeInTheDocument()

  api.rotas['GET /teste'] = () => [200, { ok: true }]
  await passar(3000)
  await expect(consulta).resolves.toEqual({ ok: true })
  expect(screen.queryByText(AVISO)).not.toBeInTheDocument()
})

it('desiste da consulta e tira o aviso depois de cerca de 1 minuto', async () => {
  const api = simularApi({ 'GET /teste': () => [503] })
  render(<AvisoDoServidor />)
  const consulta = expect(requisitar('GET', '/teste')).rejects.toThrow('O servidor ainda está acordando.')

  await passar(60_000)
  await consulta
  expect(api.enviados('GET /teste')).toHaveLength(12)
  expect(screen.queryByText(AVISO)).not.toBeInTheDocument()
  await passar(60_000)
  expect(api.enviados('GET /teste')).toHaveLength(12)
})

it('para de repetir quando a consulta é cancelada', async () => {
  const api = simularApi({ 'GET /teste': () => [503] })
  const controle = new AbortController()
  const consulta = expect(requisitar('GET', '/teste', { signal: controle.signal })).rejects.toThrow()
  await passar(0)
  controle.abort()

  await passar(60_000)
  await consulta
  expect(api.enviados('GET /teste')).toHaveLength(1)
})

it.each(['POST', 'PUT', 'DELETE'] as const)('mostra o aviso, mas nunca repete um %s', async (metodo) => {
  const api = simularApi({ [`${metodo} /teste`]: () => [503] })
  render(<AvisoDoServidor />)
  const gravacao = expect(requisitar(metodo, '/teste')).rejects.toThrow(/pode ter sido gravada/)
  await passar(30_000)
  await gravacao

  expect(api.enviados(`${metodo} /teste`)).toHaveLength(1)
  expect(screen.getByText(AVISO)).toBeInTheDocument()
})

it('não confunde o 503 da própria API com o servidor dormindo', async () => {
  const api = simularApi({ 'GET /teste': () => [503, { detail: 'A operação demorou demais.' }] })
  render(<AvisoDoServidor />)
  await expect(requisitar('GET', '/teste')).rejects.toThrow('A operação demorou demais.')
  await passar(10_000)

  expect(api.enviados('GET /teste')).toHaveLength(1)
  expect(screen.queryByText(AVISO)).not.toBeInTheDocument()
})

it('não confunde a reaplicação lenta com o servidor dormindo', async () => {
  const presa = respostaPresa()
  simularApi({ 'POST /api/regras/reaplicar': () => presa.espera })
  render(<AvisoDoServidor />)
  const reaplicacao = regras.reaplicar()
  await passar(25_000)
  expect(screen.queryByText(AVISO)).not.toBeInTheDocument()

  presa.liberar(200, { analisadas: 1, alteradas: 0 })
  await expect(reaplicacao).resolves.toEqual({ analisadas: 1, alteradas: 0 })
})

it('aparece também dentro do diálogo aberto, que cobre o resto da página', async () => {
  const api = simularApi()
  render(
    <Dialogo titulo="Teste" onFechar={() => {}}>
      <p>Conteúdo</p>
    </Dialogo>,
  )
  pedir(api)
  await passar(3000)
  expect(within(screen.getByRole('dialog')).getByText(AVISO)).toBeInTheDocument()
})

it('continua na tela enquanto outra requisição ainda espera', async () => {
  const api = simularApi()
  render(<AvisoDoServidor />)
  // Falha de rede: ninguém respondeu, então cada gravação, que não se repete, só encerra a própria espera.
  const falhar: (() => void)[] = []
  api.rotas['POST /teste'] = () => new Promise((_, recusar) => falhar.push(() => recusar(new TypeError('Failed to fetch'))))
  void requisitar('POST', '/teste').catch(() => {})
  void requisitar('POST', '/teste').catch(() => {})
  await passar(3000)

  falhar[0]?.()
  await passar(0)
  expect(screen.getByText(AVISO)).toBeInTheDocument()
  falhar[1]?.()
  await passar(0)
  expect(screen.queryByText(AVISO)).not.toBeInTheDocument()
})

describe('sem resposta nenhuma, como com a API desligada', () => {
  const SEM_RESPOSTA = /O servidor não respondeu.*acordando ou fora do ar.*1 minuto/

  it('avisa na hora, durante toda a espera, e para junto com ela', async () => {
    const api = simularApi({ 'GET /teste': () => [200, {}] })
    render(<AvisoDoServidor />)
    // Mesmo que a API tenha respondido há pouco.
    await requisitar('GET', '/teste')
    api.rotas['GET /teste'] = semResposta
    const consulta = expect(requisitar('GET', '/teste')).rejects.toThrow(/Confira sua internet/)
    for (let segundos = 0; segundos < 55; segundos += 5) {
      await passar(segundos ? 5000 : 0)
      expect(screen.getByText(SEM_RESPOSTA)).toBeInTheDocument()
    }
    await passar(5000)
    await consulta
    expect(screen.queryByText(SEM_RESPOSTA)).not.toBeInTheDocument()
  })

  it('some quando a consulta é cancelada', async () => {
    simularApi({ 'GET /teste': semResposta })
    render(<AvisoDoServidor />)
    const controle = new AbortController()
    void requisitar('GET', '/teste', { signal: controle.signal }).catch(() => {})
    await passar(1000)
    expect(screen.getByText(SEM_RESPOSTA)).toBeInTheDocument()
    controle.abort()
    await passar(0)
    expect(screen.queryByText(SEM_RESPOSTA)).not.toBeInTheDocument()
  })

  it('uma tela interna explica a espera e mostra a falha em 1 minuto, sem recomeçar sozinha', async () => {
    iniciarSessao(ANA)
    window.location.hash = '#/contas'
    const api = simularApi({ 'GET /api/contas': semResposta })
    render(<App />)
    await passar(1000)
    expect(screen.getByText(SEM_RESPOSTA)).toBeInTheDocument()
    await passar(59_000)
    expect(screen.getByRole('alert')).toHaveTextContent(/Confira sua internet/)
    expect(screen.queryByText(SEM_RESPOSTA)).not.toBeInTheDocument()
    await passar(60_000)
    expect(api.enviados('GET /api/contas')).toHaveLength(12)
  })
})
