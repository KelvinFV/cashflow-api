import { act, render, screen, waitFor } from '@testing-library/react'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { App } from '../App'
import { estadoDaSessao, iniciarSessao } from '../api/sessao'
import { ANA, respostaPresa, semRede, semResposta, simularApi, VISITANTE, type Rotas } from '../test/api'
import userEvent from '../test/usuario'

const APAGAR = 'DELETE /api/auth/visitante'
const LOGIN = 'POST /api/auth/login'
const CADASTRO = 'POST /api/auth/cadastro'
const CHAVE = 'cashflow.sessao'
const titulo = (name: string) => screen.findByRole('heading', { level: 1, name })
const assentar = () => act(() => new Promise((resolver) => setTimeout(resolver, 30)))
const sair = async () => userEvent.click(await screen.findByRole('button', { name: 'Sair' }))

function abrir(rotas: Rotas = {}, tela = '#/') {
  const api = simularApi({ [APAGAR]: () => [204], [LOGIN]: () => [200, ANA], [CADASTRO]: () => [201, ANA], ...rotas })
  window.location.hash = tela
  render(<App />)
  return api
}

async function preencher() {
  await screen.findByLabelText('E-mail')
  const nome = screen.queryByLabelText('Nome')
  if (nome) await userEvent.type(nome, 'Ana')
  await userEvent.type(screen.getByLabelText('E-mail'), 'ana@exemplo.com')
  await userEvent.type(screen.getByLabelText('Senha'), 'senha-ficticia{Enter}')
}

beforeEach(() => {
  vi.stubEnv('VITE_DEMO', 'true')
})

describe('Sair', () => {
  it('apaga a visita sem esperar a resposta, em um pedido que sobrevive ao fechar da página', async () => {
    iniciarSessao(VISITANTE)
    const presa = respostaPresa()
    const api = abrir({ [APAGAR]: () => presa.espera })
    await sair()
    await titulo('Entrar')
    expect(sessionStorage).toHaveLength(0)
    expect(api.enviados(APAGAR)).toMatchObject([{ autorizacao: 'Bearer token-v', corpo: undefined }])
    const opcoes = vi.mocked(fetch).mock.calls.find(([, { method } = {}]) => method === 'DELETE')?.[1]
    expect(opcoes).toMatchObject({ keepalive: true, redirect: 'error' })
  })

  it.each<[string, Rotas[string]]>([
    ['401', () => [401, { detail: 'Token inválido.' }]],
    ['404', () => [404]],
    ['429', () => [429, { detail: 'Muitos pedidos.' }]],
    ['502 da hospedagem', () => [502]],
    ['falta de resposta', semResposta],
    ['falta de rede', semRede],
  ])('com %s, sai do mesmo jeito, sem erro, aviso nem repetição', async (_, resposta) => {
    iniciarSessao(VISITANTE)
    const api = abrir({ [APAGAR]: resposta })
    await sair()
    await titulo('Entrar')
    await assentar()
    expect(estadoDaSessao()).toEqual({ sessao: null, expirou: null })
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
    expect(screen.queryByText(/servidor|terminou|expirou/i)).not.toBeInTheDocument()
    expect(api.enviados(APAGAR)).toHaveLength(1)
  })

  it('não chama a rota para quem tem cadastro', async () => {
    iniciarSessao(ANA)
    const api = abrir()
    await sair()
    await titulo('Entrar')
    expect(api.enviados(APAGAR)).toHaveLength(0)
  })

  it('não apaga a visita se a sessão guardada já for outra', async () => {
    iniciarSessao(VISITANTE)
    const api = abrir()
    await titulo('Painel')
    sessionStorage.setItem(CHAVE, JSON.stringify(ANA))
    await sair()
    await titulo('Entrar')
    expect(api.enviados(APAGAR)).toHaveLength(0)
  })

  it('a aba que só recebe o aviso de saída não apaga de novo', async () => {
    const outra = new BroadcastChannel(CHAVE)
    try {
      iniciarSessao(VISITANTE)
      const api = abrir()
      await titulo('Painel')
      outra.postMessage(VISITANTE.usuario.id)
      await titulo('Entrar')
      expect(api.enviados(APAGAR)).toHaveLength(0)
    } finally {
      outra.close()
    }
  })
})

describe.each([
  ['login', '#/entrar', LOGIN],
  ['cadastro', '#/cadastro', CADASTRO],
])('trocar a visita pelo %s', (_, tela, rota) => {
  it('apaga a visita só depois de dar certo, com o token dela', async () => {
    iniciarSessao(VISITANTE)
    const presa = respostaPresa()
    const api = abrir({ [rota]: () => presa.espera, [APAGAR]: () => [500] }, tela)
    await preencher()
    await waitFor(() => expect(api.enviados(rota)).toHaveLength(1))
    expect(api.enviados(APAGAR)).toHaveLength(0)

    presa.liberar(200, ANA)
    await titulo('Painel')
    await assentar()
    expect(api.enviados(APAGAR).map(({ autorizacao }) => autorizacao)).toEqual(['Bearer token-v'])
    expect(estadoDaSessao().sessao).toEqual(ANA)
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })

  it('não apaga se não der certo', async () => {
    iniciarSessao(VISITANTE)
    const api = abrir({ [rota]: () => [401, { detail: 'Recusado.' }] }, tela)
    await preencher()
    await screen.findByRole('alert')
    await assentar()
    expect(api.enviados(APAGAR)).toHaveLength(0)
    expect(estadoDaSessao().sessao).toEqual(VISITANTE)
  })

  it('sem visita aberta, não há o que apagar', async () => {
    const api = abrir({}, tela)
    await preencher()
    await titulo('Painel')
    expect(api.enviados(APAGAR)).toHaveLength(0)
  })
})
