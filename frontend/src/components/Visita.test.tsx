import { act, fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { App } from '../App'
import { estadoDaSessao, iniciarSessao } from '../api/sessao'
import { ANA, respostaPresa, semRede, semResposta, simularApi, VISITANTE, type Resposta, type Rotas } from '../test/api'
import userEvent from '../test/usuario'

const CRIAR = 'POST /api/auth/visitante'
const SAUDE = 'GET /api/saude'
const botao = () => screen.findByRole('button', { name: 'Entrar como visitante' })
const painel = () => screen.findByRole('heading', { level: 1, name: 'Painel' })

function abrir(rotas: Rotas = {}, tela = '#/entrar') {
  const api = simularApi({ [SAUDE]: () => [200, { status: 'ok' }], [CRIAR]: () => [201, VISITANTE], ...rotas })
  window.location.hash = tela
  render(<App />)
  return api
}

beforeEach(() => {
  vi.stubEnv('VITE_DEMO', 'true')
})

describe('entrar como visitante', () => {
  it.each(['#/entrar', '#/cadastro'])('entra a partir de %s, sem enviar token', async (tela) => {
    const api = abrir({}, tela)
    expect(await screen.findByText('Dados fictícios, sem cadastro.')).toBeInTheDocument()
    await userEvent.click(await botao())

    expect(await painel()).toBeInTheDocument()
    expect(api.enviados(CRIAR)).toMatchObject([{ autorizacao: null, corpo: undefined }])
    expect(estadoDaSessao().sessao).toEqual(VISITANTE)
  })

  it.each(['', 'false'])('não existe com VITE_DEMO=%j', async (valor) => {
    vi.stubEnv('VITE_DEMO', valor)
    abrir()
    await screen.findByRole('heading', { name: 'Entrar' })
    expect(screen.queryByText(/visitante/)).not.toBeInTheDocument()
  })

  it('cria um só visitante com clique duplo e troca de tela durante a espera', async () => {
    const presa = respostaPresa()
    const api = abrir({ [CRIAR]: () => presa.espera })
    await userEvent.dblClick(await botao())
    await userEvent.click(screen.getByRole('link', { name: 'Criar cadastro' }))
    await screen.findByRole('heading', { level: 1, name: 'Criar cadastro' })
    const esperando = screen.getByRole('button', { name: 'Preparando a visita…' })
    expect(esperando).toHaveAttribute('aria-disabled', 'true')
    await userEvent.click(esperando)

    presa.liberar(201, VISITANTE)
    expect(await painel()).toBeInTheDocument()
    expect(api.enviados(CRIAR)).toHaveLength(1)
  })

  it.each<[string, Resposta, RegExp]>([
    ['404', [404, { detail: 'Recurso não encontrado.' }], /não está disponível agora\. Você ainda pode criar um cadastro/],
    ['429', [429, { detail: 'Muitas visitas.' }, { 'Retry-After': '540' }], /^Muitas visitas\. Você pode .* em 9 minutos\.$/],
    ['503 da API', [503, { detail: 'A demonstração está cheia.' }], /^A demonstração está cheia\.$/],
    ['503 da hospedagem', [503], /ainda está acordando/],
  ])('explica um %s sem repetir o pedido e deixa tentar de novo', async (_, resposta, mensagem) => {
    const api = abrir({ [CRIAR]: () => resposta })
    await userEvent.click(await botao())
    expect(await screen.findByRole('alert')).toHaveTextContent(mensagem)
    expect(api.enviados(CRIAR)).toHaveLength(1)

    api.rotas[CRIAR] = () => [201, VISITANTE]
    await userEvent.click(await botao())
    expect(await painel()).toBeInTheDocument()
  })

  it('não cria visitante sem internet, e avisa na hora', async () => {
    const api = abrir({ [SAUDE]: semRede })
    await userEvent.click(await botao())
    expect(await screen.findByRole('alert')).toHaveTextContent(/Não foi possível falar com o servidor/)
    expect(api.enviados(CRIAR)).toHaveLength(0)
  })

  describe('com o servidor dormindo', () => {
    beforeEach(() => {
      vi.useFakeTimers()
    })
    afterEach(() => {
      vi.useRealTimers()
    })
    const passar = (ms: number) => act(() => vi.advanceTimersByTimeAsync(ms))

    it('também espera quando a hospedagem responde sem CORS, e explica a dúvida', async () => {
      const api = abrir({ [SAUDE]: semResposta })
      await passar(0)
      fireEvent.click(screen.getByRole('button', { name: 'Entrar como visitante' }))
      await passar(12_000)
      expect(within(screen.getByRole('region')).getByRole('status')).toHaveTextContent(/não respondeu.*pode estar acordando.*até 1 minuto/)
      expect(screen.getByText('Esperando há 12 s')).toBeInTheDocument()
      expect(screen.queryByRole('alert')).not.toBeInTheDocument()

      api.rotas[SAUDE] = () => [200, { status: 'ok' }]
      await passar(5000)
      expect(api.enviados(CRIAR)).toHaveLength(1)
      expect(estadoDaSessao().sessao).toEqual(VISITANTE)
    })

    it('explica a espera, conta o tempo e só cria o visitante depois que ele acorda', async () => {
      const api = abrir({ [SAUDE]: () => [502] })
      await passar(0)
      fireEvent.click(screen.getByRole('button', { name: 'Entrar como visitante' }))
      await passar(12_000)
      expect(screen.getByText(/dorme quando ninguém usa.*até 1 minuto/)).toBeInTheDocument()
      expect(screen.getByText('Acordando há 12 s')).toBeInTheDocument()
      expect(api.enviados(SAUDE).length).toBeGreaterThan(1)
      expect(api.enviados(CRIAR)).toHaveLength(0)

      api.rotas[SAUDE] = () => [200, { status: 'ok' }]
      await passar(5000)
      expect(api.enviados(CRIAR)).toHaveLength(1)
      expect(estadoDaSessao().sessao).toEqual(VISITANTE)
    })
  })
})

describe('durante a visita', () => {
  it('mostra a faixa, e ela não aparece para quem tem cadastro', async () => {
    iniciarSessao(VISITANTE)
    abrir({}, '#/')
    await painel()
    expect(screen.getByRole('complementary', { name: 'Sobre esta visita' })).toHaveTextContent(/Não importe um extrato real/)

    act(() => iniciarSessao(ANA))
    expect(screen.queryByRole('complementary')).not.toBeInTheDocument()
  })

  it('cria o cadastro próprio sem perder a visita antes da hora', async () => {
    iniciarSessao(VISITANTE)
    abrir({ 'POST /api/auth/cadastro': () => [201, ANA] }, '#/')
    await painel()
    await userEvent.click(screen.getByRole('link', { name: 'Criar meu cadastro' }))
    expect(await screen.findByText(/Sua visita continua aberta/)).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /visita/ })).not.toBeInTheDocument()
    expect(estadoDaSessao().sessao).toEqual(VISITANTE)

    await userEvent.click(screen.getByRole('link', { name: 'Voltar para a visita' }))
    await painel()
    await userEvent.click(screen.getByRole('link', { name: 'Criar meu cadastro' }))
    await userEvent.type(await screen.findByLabelText('Nome'), 'Ana')
    await userEvent.type(screen.getByLabelText('E-mail'), 'ana@exemplo.com')
    await userEvent.type(screen.getByLabelText('Senha'), 'senha-ficticia{Enter}')
    expect(await painel()).toBeInTheDocument()
    expect(estadoDaSessao().sessao).toEqual(ANA)
  })

  it('oferece os extratos de exemplo na tela Importar, na base do site', async () => {
    vi.stubEnv('BASE_URL', '/cashflow-api/')
    iniciarSessao(VISITANTE)
    abrir({ 'GET /api/importacoes/perfis': () => [200, []] }, '#/importar')
    const links = within(await screen.findByRole('list', { name: 'Arquivos de exemplo' })).getAllByRole('link')
    expect(links.map((link) => link.getAttribute('href'))).toEqual([
      '/cashflow-api/samples/banco-aurora.csv',
      '/cashflow-api/samples/banco-aurora-sobreposto.csv',
      '/cashflow-api/samples/cartao-horizonte.csv',
    ])
    expect(await screen.findByLabelText('Arquivo do extrato')).toHaveAccessibleDescription(/arquivos de exemplo/)
  })

  it('não oferece os exemplos a quem tem cadastro', async () => {
    iniciarSessao(ANA)
    abrir({ 'GET /api/importacoes/perfis': () => [200, []] }, '#/importar')
    expect(await screen.findByLabelText('Arquivo do extrato')).toHaveAccessibleDescription(/aplicativo do banco/)
    expect(screen.queryByRole('list', { name: 'Arquivos de exemplo' })).not.toBeInTheDocument()
  })

  it('explica a visita vencida e começa outra', async () => {
    iniciarSessao(VISITANTE)
    const api = abrir({ 'GET /api/relatorios/resumo': () => [401, { detail: 'Token expirado.' }] }, '#/')
    expect(await screen.findByText(/Sua visita terminou/)).toBeInTheDocument()
    expect(screen.queryByText(/Sua sessão expirou/)).not.toBeInTheDocument()

    delete api.rotas['GET /api/relatorios/resumo']
    await userEvent.click(screen.getByRole('button', { name: 'Começar outra visita' }))
    expect(await painel()).toBeInTheDocument()
    expect(api.enviados(CRIAR)).toHaveLength(1)
  })
})

describe('limite de tentativas', () => {
  const LIMITE: Resposta = [429, { detail: 'Muitas tentativas em pouco tempo.' }, { 'Retry-After': '900' }]

  it.each([
    ['login', '#/entrar', 'Entrar'],
    ['cadastro', '#/cadastro', 'Criar cadastro'],
  ])('mostra no %s a mensagem da API e o tempo de espera', async (rota, tela, nomeDoBotao) => {
    abrir({ [`POST /api/auth/${rota}`]: () => LIMITE }, tela)
    const email = await screen.findByLabelText('E-mail')
    if (rota === 'cadastro') await userEvent.type(screen.getByLabelText('Nome'), 'Ana')
    await userEvent.type(email, 'ana@exemplo.com')
    await userEvent.type(screen.getByLabelText('Senha'), 'senha-ficticia')
    await userEvent.click(screen.getByRole('button', { name: nomeDoBotao }))

    await waitFor(() =>
      expect(screen.getByRole('alert')).toHaveTextContent(
        'Muitas tentativas em pouco tempo. Você pode tentar de novo em 15 minutos.',
      ),
    )
    expect(email).toHaveValue('ana@exemplo.com')
  })
})
