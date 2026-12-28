import { act, fireEvent, render, screen, waitFor } from '@testing-library/react'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { App } from '../App'
import { estadoDaSessao, iniciarSessao } from '../api/sessao'
import { ANA, BIA, respostaPresa, simularApi, VISITANTE, type Resposta, type Rotas } from '../test/api'
import userEvent from '../test/usuario'

const CRIAR = 'POST /api/auth/visitante'
const SAUDE = 'GET /api/saude'
const LOGIN = 'POST /api/auth/login'
const CADASTRO = 'POST /api/auth/cadastro'
const TELAS = [
  { tela: '#/entrar', envio: 'Entrar', rota: LOGIN, outra: 'Criar cadastro' },
  { tela: '#/cadastro', envio: 'Criar cadastro', rota: CADASTRO, outra: 'Entrar' },
]
const titulo = (name: string) => screen.findByRole('heading', { level: 1, name })
const convite = () => screen.getByRole('button', { name: 'Entrar como visitante' })
const cancelar = () => screen.getByRole('button', { name: 'Cancelar' })
const assentar = () => act(() => new Promise((resolver) => setTimeout(resolver, 30)))

function abrir(rotas: Rotas = {}, tela = '#/entrar') {
  const api = simularApi({
    [SAUDE]: () => [200, { status: 'ok' }],
    [CRIAR]: () => [201, VISITANTE],
    [LOGIN]: () => [200, ANA],
    [CADASTRO]: () => [201, ANA],
    ...rotas,
  })
  window.location.hash = tela
  return { api, ...render(<App />) }
}

async function preencher() {
  const nome = screen.queryByLabelText('Nome')
  if (nome) await userEvent.type(nome, 'Ana')
  await userEvent.type(await screen.findByLabelText('E-mail'), 'ana@exemplo.com')
  await userEvent.type(screen.getByLabelText('Senha'), 'senha-ficticia')
}

beforeEach(() => {
  vi.stubEnv('VITE_DEMO', 'true')
})

describe.each(TELAS)('em $tela, com a visita em andamento', ({ tela, envio, rota }) => {
  it('o formulário não envia, explica por quê e volta a valer depois de cancelar', async () => {
    const presa = respostaPresa()
    const { api } = abrir({ [CRIAR]: () => presa.espera }, tela)
    await titulo(envio)
    await preencher()
    await userEvent.click(convite())
    await waitFor(() => expect(api.enviados(CRIAR)).toHaveLength(1))

    const enviar = screen.getByRole('button', { name: envio })
    expect(enviar).toHaveAttribute('aria-disabled', 'true')
    expect(enviar).toHaveAccessibleDescription(/visita está sendo preparada.*cancele a visita/)
    await userEvent.click(enviar)
    await userEvent.type(screen.getByLabelText('Senha'), '{Enter}')
    // O leitor de tela lê a explicação junto com o botão.
    expect(enviar).toHaveFocus()
    expect(api.enviados(rota)).toHaveLength(0)

    await userEvent.click(cancelar())
    expect(convite()).toHaveFocus()
    expect(convite()).toHaveAttribute('aria-disabled', 'false')
    expect(enviar).not.toHaveAccessibleDescription()
    expect(screen.queryByRole('button', { name: 'Cancelar' })).not.toBeInTheDocument()

    await userEvent.click(enviar)
    await titulo('Painel')
    presa.liberar(201, VISITANTE)
    await assentar()
    expect(estadoDaSessao().sessao).toEqual(ANA)
    expect(api.enviados(rota)).toHaveLength(1)
  })

  it('com o formulário em andamento, a visita não começa e explica por quê', async () => {
    const presa = respostaPresa()
    const { api } = abrir({ [rota]: () => presa.espera }, tela)
    await titulo(envio)
    await preencher()
    await userEvent.keyboard('{Enter}')
    await waitFor(() => expect(api.enviados(rota)).toHaveLength(1))

    expect(convite()).toHaveAttribute('aria-disabled', 'true')
    expect(convite()).toHaveAccessibleDescription(/Espere a resposta/)
    await userEvent.click(convite())
    await assentar()
    // O único é o do formulário, que também acorda o servidor.
    expect(api.enviados(SAUDE)).toHaveLength(1)
    expect(api.enviados(CRIAR)).toHaveLength(0)

    presa.liberar(401, { detail: 'Recusado.' })
    await waitFor(() => expect(convite()).toHaveAttribute('aria-disabled', 'false'))
    expect(convite()).not.toHaveAccessibleDescription()
  })
})

it.each(['a visita', 'o formulário'])('no mesmo instante, só vale o primeiro: %s', async (primeiro) => {
  const { api } = abrir({ [CRIAR]: () => [500], [LOGIN]: () => [401, { detail: 'Recusado.' }] })
  await titulo('Entrar')
  await preencher()
  const cliques = [convite(), screen.getByRole('button', { name: 'Entrar' })]
  if (primeiro === 'o formulário') cliques.reverse()
  act(() => cliques.forEach((botao) => botao.click()))
  await screen.findByRole('alert')
  await assentar()
  expect(api.enviados(CRIAR)).toHaveLength(primeiro === 'a visita' ? 1 : 0)
  expect(api.enviados(LOGIN)).toHaveLength(primeiro === 'a visita' ? 0 : 1)
})

describe('cancelar a visita', () => {
  it('enquanto o servidor acorda, não cria o visitante depois', async () => {
    const saude = respostaPresa()
    const { api } = abrir({ [SAUDE]: () => saude.espera })
    await titulo('Entrar')
    await userEvent.click(convite())
    await userEvent.click(cancelar())
    saude.liberar(200, { status: 'ok' })
    await assentar()
    expect(api.enviados(CRIAR)).toHaveLength(0)
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })

  it.each<[string, Resposta]>([
    ['o visitante', [201, VISITANTE]],
    ['uma falha', [503, { detail: 'Cheia.' }]],
  ])('com o POST já enviado, descarta %s', async (_, resposta) => {
    const presa = respostaPresa()
    const { api } = abrir({ [CRIAR]: () => presa.espera })
    await titulo('Entrar')
    await userEvent.click(convite())
    await waitFor(() => expect(api.enviados(CRIAR)).toHaveLength(1))
    await userEvent.click(cancelar())
    presa.liberar(...resposta)
    await assentar()
    expect(estadoDaSessao()).toEqual({ sessao: null, expirou: null })
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
    expect(convite()).toBeInTheDocument()
  })

  it('a resposta da cancelada não interfere na visita seguinte', async () => {
    const [primeira, segunda] = [respostaPresa(), respostaPresa()]
    const { api } = abrir({ [CRIAR]: () => primeira.espera })
    await titulo('Entrar')
    await userEvent.click(convite())
    await waitFor(() => expect(api.enviados(CRIAR)).toHaveLength(1))
    await userEvent.click(cancelar())
    api.rotas[CRIAR] = () => segunda.espera
    await userEvent.click(convite())
    await waitFor(() => expect(api.enviados(CRIAR)).toHaveLength(2))

    primeira.liberar(201, { ...VISITANTE, token: 'token-velho' })
    await assentar()
    expect(estadoDaSessao().sessao).toBeNull()
    expect(cancelar()).toBeInTheDocument()
    segunda.liberar(201, VISITANTE)
    await titulo('Painel')
    expect(estadoDaSessao().sessao).toEqual(VISITANTE)
  })

  it('sair da tela durante a espera também não cria o visitante', async () => {
    const saude = respostaPresa()
    const { api, unmount } = abrir({ [SAUDE]: () => saude.espera })
    await titulo('Entrar')
    await userEvent.click(convite())
    unmount()
    saude.liberar(200, { status: 'ok' })
    await assentar()
    expect(api.enviados(CRIAR)).toHaveLength(0)
  })
})

describe.each(TELAS)('em $tela, com uma visita aberta e o envio em andamento', ({ tela, envio, rota, outra }) => {
  async function enviarComVisita() {
    const presa = respostaPresa()
    iniciarSessao(VISITANTE)
    const { api } = abrir({ [rota]: () => presa.espera }, tela)
    await titulo(envio)
    await preencher()
    await userEvent.keyboard('{Enter}')
    await waitFor(() => expect(api.enviados(rota)).toHaveLength(1))
    return presa
  }

  it('não deixa voltar para a visita nem trocar de tela, e entra quando a resposta chega', async () => {
    const presa = await enviarComVisita()
    const voltar = screen.getByRole('link', { name: 'Voltar para a visita' })
    expect(voltar).toHaveAttribute('aria-disabled', 'true')
    expect(voltar).toHaveAccessibleDescription(/Espere a resposta/)
    for (const link of [voltar, screen.getByRole('link', { name: outra })]) {
      fireEvent.click(link)
      await assentar()
      expect(window.location.hash).toBe(tela)
    }
    presa.liberar(200, ANA)
    await titulo('Painel')
    expect(estadoDaSessao().sessao).toEqual(ANA)
  })

  it('depois de uma falha, o link volta a funcionar', async () => {
    const presa = await enviarComVisita()
    presa.liberar(429, { detail: 'Muitas tentativas.' })
    await screen.findByRole('alert')
    await userEvent.click(screen.getByRole('link', { name: 'Voltar para a visita' }))
    await titulo('Painel')
    expect(estadoDaSessao().sessao).toEqual(VISITANTE)
  })

  it('pelo voltar do navegador, a resposta ainda vale', async () => {
    const presa = await enviarComVisita()
    act(() => {
      window.location.hash = '#/'
    })
    await titulo('Painel')
    presa.liberar(200, ANA)
    await waitFor(() => expect(estadoDaSessao().sessao).toEqual(ANA))
    expect(screen.queryByRole('complementary', { name: 'Sobre esta visita' })).not.toBeInTheDocument()
    expect(screen.getByText('Ana')).toBeInTheDocument()
  })

  it('pelo voltar do navegador, não troca uma sessão que começou depois', async () => {
    const presa = await enviarComVisita()
    act(() => {
      window.location.hash = '#/'
    })
    await titulo('Painel')
    act(() => iniciarSessao(BIA))
    presa.liberar(200, ANA)
    await assentar()
    expect(estadoDaSessao().sessao).toEqual(BIA)
  })
})
