import { render, screen, waitFor, within } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { App } from '../App'
import { requisitar } from '../api/cliente'
import { estadoDaSessao, iniciarSessao } from '../api/sessao'
import { ANA, BANCO, simularApi, VISITANTE, type Resposta, type Rotas } from '../test/api'
import userEvent from '../test/usuario'

const LIMITE: Resposta = [429, { detail: 'Muitos pedidos.' }, { 'Retry-After': '120' }]
const ESPERE = 'Muitos pedidos. Você pode tentar de novo em 2 minutos.'

function abrir(tela: string, rotas: Rotas = {}) {
  const api = simularApi(rotas)
  window.location.hash = tela
  render(<App />)
  return api
}

describe.each([
  ['login', '#/entrar', 'Entrar'],
  ['cadastro', '#/cadastro', 'Criar cadastro'],
])('429 no %s', (rota, tela, nomeDoBotao) => {
  async function enviar() {
    if (rota === 'cadastro') await userEvent.type(await screen.findByLabelText('Nome'), 'Ana')
    await userEvent.type(await screen.findByLabelText('E-mail'), 'ana@exemplo.com')
    await userEvent.type(screen.getByLabelText('Senha'), 'senha-ficticia')
    await userEvent.click(screen.getByRole('button', { name: nomeDoBotao }))
  }

  it.each<[string, Resposta, string]>([
    ['sem Retry-After', [429, { detail: 'Muitos pedidos.' }], 'Muitos pedidos.'],
    ['sem corpo', [429], 'Foram muitas tentativas seguidas. Espere um pouco antes de tentar de novo.'],
    ['com data', [429, { detail: 'Muitos pedidos.' }, { 'Retry-After': 'Mon, 28 Dec 2026 10:00:00 GMT' }], 'Muitos pedidos.'],
    ['com zero', [429, { detail: 'Muitos pedidos.' }, { 'Retry-After': '0' }], 'Muitos pedidos.'],
  ])('%s, não inventa um tempo e envia uma vez só', async (_, resposta, texto) => {
    const api = abrir(tela, { [`POST /api/auth/${rota}`]: () => resposta })
    await enviar()
    expect((await screen.findByRole('alert')).textContent).toBe(texto)
    expect(api.enviados(`POST /api/auth/${rota}`)).toHaveLength(1)
    expect(estadoDaSessao()).toEqual({ sessao: null, expirou: null })
  })

  it('guarda o que foi digitado e deixa tentar de novo', async () => {
    const api = abrir(tela, { [`POST /api/auth/${rota}`]: () => LIMITE })
    await enviar()
    expect((await screen.findByRole('alert')).textContent).toBe(ESPERE)
    expect(screen.getByLabelText('Senha')).toHaveValue('senha-ficticia')

    api.rotas[`POST /api/auth/${rota}`] = () => [200, ANA]
    await userEvent.click(screen.getByRole('button', { name: nomeDoBotao }))
    expect(await screen.findByRole('heading', { level: 1, name: 'Painel' })).toBeInTheDocument()
  })
})

describe('429 em telas internas', () => {
  it('uma lista mostra o tempo, não insiste sozinha e volta com o botão', async () => {
    iniciarSessao(VISITANTE)
    const api = abrir('#/contas', { 'GET /api/contas': () => LIMITE })
    const alerta = await screen.findByRole('alert')
    expect(alerta).toHaveTextContent(ESPERE)
    // Uma falha passageira se repete depois de 1 s; o limite, não.
    await new Promise((resolver) => setTimeout(resolver, 1300))
    expect(api.enviados('GET /api/contas')).toHaveLength(1)
    expect(estadoDaSessao().sessao).toEqual(VISITANTE)

    api.rotas['GET /api/contas'] = () => [200, [BANCO]]
    await userEvent.click(within(alerta).getByRole('button', { name: 'Tentar de novo' }))
    expect(await screen.findByText('Banco')).toBeInTheDocument()
  })

  it('uma gravação mantém o diálogo com o que foi digitado, sem falar em gravação incerta', async () => {
    iniciarSessao(VISITANTE)
    const api = abrir('#/categorias', { 'POST /api/categorias': () => LIMITE })
    await userEvent.click(await screen.findByRole('button', { name: /(Criar|Nova) categoria/ }))
    const dialogo = within(screen.getByRole('dialog'))
    await userEvent.type(dialogo.getByLabelText(/Nome/), 'Viagem{Enter}')
    await waitFor(() => expect(dialogo.getByRole('alert')).toHaveTextContent(ESPERE))
    expect(dialogo.getByRole('alert')).not.toHaveTextContent(/pode ter sido gravada/)
    expect(dialogo.getByLabelText(/Nome/)).toHaveValue('Viagem')
    expect(api.enviados('POST /api/categorias')).toHaveLength(1)
  })

  it.each(['GET', 'POST', 'PUT', 'DELETE'] as const)('um %s leva status e tempo no erro, sem repetir', async (metodo) => {
    const api = simularApi({ [`${metodo} /teste`]: () => LIMITE })
    await expect(requisitar(metodo, '/teste')).rejects.toMatchObject({ status: 429, message: ESPERE })
    expect(api.pedidos).toHaveLength(1)
  })

  it('só o 429 usa o Retry-After', async () => {
    simularApi({ 'POST /teste': () => [503, { detail: 'Ocupada.' }, { 'Retry-After': '120' }] })
    await expect(requisitar('POST', '/teste')).rejects.toMatchObject({ message: 'Ocupada.' })
  })
})
