import { act, fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import { StrictMode } from 'react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { App } from '../App'
import { estadoDaSessao } from '../api/sessao'
import { respostaPresa, semRede, simularApi, VISITANTE, type Resposta, type Rotas } from '../test/api'
import userEvent from '../test/usuario'

const CRIAR = 'POST /api/auth/visitante'
const SAUDE = 'GET /api/saude'
const LOGIN = 'POST /api/auth/login'
const botao = () => screen.findByRole('button', { name: 'Entrar como visitante' })
const esperando = () => screen.getByRole('button', { name: 'Preparando a visita…' })
const quadro = () => within(screen.getByRole('region', { name: 'Conheça o CashFlow agora' }))
const painel = () => screen.findByRole('heading', { level: 1, name: 'Painel' })
const titulo = (name: string) => screen.findByRole('heading', { level: 1, name })
/** Tempo de verdade para o que já chegou se resolver. */
const assentar = () => act(() => new Promise((resolver) => setTimeout(resolver, 30)))

function abrir(rotas: Rotas = {}, tela = '#/entrar') {
  const api = simularApi({ [SAUDE]: () => [200, { status: 'ok' }], [CRIAR]: () => [201, VISITANTE], ...rotas })
  window.location.hash = tela
  return { api, ...render(<App />) }
}

beforeEach(() => {
  vi.stubEnv('VITE_DEMO', 'true')
})

describe('um visitante só', () => {
  it.each(['{Enter>8/}', '{Enter}{Enter}{Enter}', '    '])('com o teclado repetindo "%s"', async (teclas) => {
    const presa = respostaPresa()
    const { api } = abrir({ [CRIAR]: () => presa.espera })
    const alvo = await botao()
    act(() => alvo.focus())
    await userEvent.keyboard(teclas)
    await waitFor(() => expect(api.enviados(CRIAR)).toHaveLength(1))
    await userEvent.keyboard(teclas)

    presa.liberar(201, VISITANTE)
    await painel()
    expect(api.enviados(CRIAR)).toHaveLength(1)
    expect(api.enviados(SAUDE)).toHaveLength(1)
  })

  it('com dois cliques no mesmo instante, antes de a tela se redesenhar', async () => {
    const { api } = abrir()
    const alvo = await botao()
    act(() => {
      alvo.click()
      alvo.click()
    })
    await painel()
    expect(api.enviados(CRIAR)).toHaveLength(1)
  })

  it('com o StrictMode, que o site usa', async () => {
    const api = simularApi({ [SAUDE]: () => [200, { status: 'ok' }], [CRIAR]: () => [201, VISITANTE] })
    window.location.hash = '#/entrar'
    render(
      <StrictMode>
        <App />
      </StrictMode>,
    )
    await userEvent.dblClick(await botao())
    await painel()
    expect(api.enviados(CRIAR)).toHaveLength(1)
  })

  it('indo e voltando entre Entrar e Criar cadastro enquanto o servidor é chamado', async () => {
    const saude = respostaPresa()
    const { api } = abrir({ [SAUDE]: () => saude.espera })
    await userEvent.click(await botao())
    for (const [link, pagina] of [
      ['Criar cadastro', 'Criar cadastro'],
      ['Entrar', 'Entrar'],
      ['Criar cadastro', 'Criar cadastro'],
    ] as const) {
      await userEvent.click(screen.getByRole('link', { name: link }))
      await titulo(pagina)
      await userEvent.click(esperando())
    }
    expect(api.enviados(SAUDE)).toHaveLength(1)
    expect(api.enviados(CRIAR)).toHaveLength(0)

    saude.liberar(200, { status: 'ok' })
    await painel()
    expect(api.enviados(CRIAR)).toHaveLength(1)
    expect(estadoDaSessao().sessao).toEqual(VISITANTE)
  })

  it('mostra na outra tela o erro que chegou depois da troca', async () => {
    const presa = respostaPresa()
    abrir({ [CRIAR]: () => presa.espera })
    await userEvent.click(await botao())
    await userEvent.click(screen.getByRole('link', { name: 'Criar cadastro' }))
    await titulo('Criar cadastro')
    presa.liberar(503, { detail: 'A demonstração está cheia.' })
    expect(await screen.findByRole('alert')).toHaveTextContent(/^A demonstração está cheia\.$/)
  })

  it('não repete sozinho o POST que caiu depois de o servidor acordar', async () => {
    const { api } = abrir({ [CRIAR]: semRede })
    await userEvent.click(await botao())
    expect(await screen.findByRole('alert')).toHaveTextContent(/Não foi possível falar com o servidor/)
    // Não há lista para conferir: a mensagem das gravações comuns não serve aqui.
    expect(screen.getByRole('alert')).not.toHaveTextContent(/pode ter sido gravada/)
    await assentar()
    expect(api.enviados(CRIAR)).toHaveLength(1)
    expect(estadoDaSessao().sessao).toBeNull()

    api.rotas[CRIAR] = () => [201, VISITANTE]
    await userEvent.click(await botao())
    await painel()
    expect(api.enviados(CRIAR)).toHaveLength(2)
  })

  it('não entra com uma resposta 201 ilegível', async () => {
    const { api } = abrir({ [CRIAR]: () => [201] })
    await userEvent.click(await botao())
    expect(await screen.findByRole('alert')).toHaveTextContent(/resposta inesperada/)
    expect(api.enviados(CRIAR)).toHaveLength(1)
    expect(estadoDaSessao().sessao).toBeNull()
  })
})

it('não abre a visita se a pessoa saiu da página antes da resposta', async () => {
  const presa = respostaPresa()
  const { api, unmount } = abrir({ [CRIAR]: () => presa.espera })
  await userEvent.click(await botao())
  await waitFor(() => expect(api.enviados(CRIAR)).toHaveLength(1))
  unmount()
  presa.liberar(201, VISITANTE)
  await assentar()
  expect(estadoDaSessao().sessao).toBeNull()
  expect(sessionStorage).toHaveLength(0)
})

describe('respostas da API', () => {
  it.each<[string, Resposta | typeof semRede, RegExp]>([
    ['404 sem corpo', [404], /não está disponível agora\. Você ainda pode criar um cadastro\.$/],
    ['429 sem Retry-After', [429, { detail: 'Muitas visitas.' }], /^Muitas visitas\.$/],
    ['429 sem corpo', [429], /^Foram muitas tentativas seguidas\. Espere um pouco antes de tentar de novo\.$/],
    [
      '429 sem corpo e com Retry-After',
      [429, undefined, { 'Retry-After': '30' }],
      /^Foram muitas .* de novo\. Você pode tentar de novo em 1 minuto\.$/,
    ],
    ['429 com o tempo já no texto', [429, { detail: 'Espere 5 minutos.' }, { 'Retry-After': '250' }], /^Espere 5 minutos\.$/],
    ['500 com detail', [500, { detail: 'Falha interna.' }], /^Falha interna\.$/],
    ['500 sem corpo', [500], /^O servidor está com problemas\. Tente de novo em instantes\.$/],
    ['502 da hospedagem', [502], /ainda está acordando/],
    ['504 da hospedagem', [504], /ainda está acordando/],
    ['sem rede', semRede, /^Não foi possível falar com o servidor\. Confira sua internet/],
  ])('explica %s, com um POST só', async (_, resposta, mensagem) => {
    const { api } = abrir({ [CRIAR]: typeof resposta === 'function' ? resposta : () => resposta })
    await userEvent.click(await botao())
    expect(await quadro().findByRole('alert')).toHaveTextContent(mensagem)
    expect(api.enviados(CRIAR)).toHaveLength(1)
    expect(await botao()).toHaveAttribute('aria-disabled', 'false')
    expect(estadoDaSessao()).toEqual({ sessao: null, expirou: null })
  })

  it.each(['0', '-5', '1.5', 'abc', 'Mon, 28 Dec 2026 10:00:00 GMT'])(
    'não inventa um tempo com Retry-After: %s',
    async (retryAfter) => {
      abrir({ [CRIAR]: () => [429, { detail: 'Muitas visitas.' }, { 'Retry-After': retryAfter }] })
      await userEvent.click(await botao())
      expect(await screen.findByRole('alert')).toHaveTextContent(/^Muitas visitas\.$/)
    },
  )

  it.each<[string, Resposta]>([
    ['500', [500, { detail: 'Falha interna.' }]],
    ['404', [404, { detail: 'Recurso não encontrado.' }]],
    ['503 da API', [503, { detail: 'Ocupada.' }]],
  ])('um %s em /api/saude já prova que o servidor acordou', async (_, resposta) => {
    const { api } = abrir({ [SAUDE]: () => resposta })
    await userEvent.click(await botao())
    await painel()
    expect(api.enviados(SAUDE)).toHaveLength(1)
    expect(api.enviados(CRIAR)).toHaveLength(1)
  })

  it('não envia token nem corpo ao acordar o servidor', async () => {
    const { api } = abrir()
    await userEvent.click(await botao())
    await painel()
    expect(api.enviados(SAUDE)).toMatchObject([{ autorizacao: null, corpo: undefined }])
  })
})

describe('servidor que demora ou não acorda', () => {
  beforeEach(() => {
    vi.useFakeTimers()
    // O AbortSignal.timeout usa o relógio de verdade; este obedece ao do teste.
    vi.spyOn(AbortSignal, 'timeout').mockImplementation((ms) => {
      const controle = new AbortController()
      setTimeout(() => controle.abort(new DOMException('Tempo esgotado', 'TimeoutError')), ms)
      return controle.signal
    })
  })
  afterEach(() => {
    vi.useRealTimers()
  })
  const passar = (ms: number) => act(() => vi.advanceTimersByTimeAsync(ms))

  /** Como no navegador: a requisição só termina quando o limite de tempo a cancela. */
  const pendurada = () => {
    const signal = vi.mocked(fetch).mock.calls.at(-1)?.[1]?.signal
    return new Promise<Resposta>((_, recusar) => signal?.addEventListener('abort', () => recusar(signal.reason)))
  }
  async function clicar() {
    await passar(0)
    fireEvent.click(screen.getByRole('button', { name: 'Entrar como visitante' }))
    await passar(0)
  }

  it('desiste depois de 1 minuto de 502, sem criar visitante, e deixa tentar de novo', async () => {
    const { api } = abrir({ [SAUDE]: () => [502] })
    await clicar()
    await passar(54_000)
    expect(esperando()).toBeInTheDocument()
    await passar(10_000)
    expect(screen.getByRole('alert')).toHaveTextContent(/ainda está acordando/)
    expect(screen.queryByText(/Acordando há/)).not.toBeInTheDocument()
    expect(api.enviados(CRIAR)).toHaveLength(0)
    const tentativas = api.enviados(SAUDE).length
    await passar(120_000)
    expect(api.enviados(SAUDE)).toHaveLength(tentativas)

    api.rotas[SAUDE] = () => [200, { status: 'ok' }]
    await clicar()
    await passar(10)
    expect(api.enviados(CRIAR)).toHaveLength(1)
    expect(estadoDaSessao().sessao).toEqual(VISITANTE)
  })

  it('desiste em 90 s quando a chamada fica pendurada, sem criar visitante', async () => {
    const { api } = abrir({ [SAUDE]: pendurada })
    await clicar()
    await passar(89_000)
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
    await passar(1500)
    expect(screen.getByRole('alert')).toHaveTextContent(/^O servidor demorou demais para responder/)
    expect(api.enviados(SAUDE)).toHaveLength(1)
    expect(api.enviados(CRIAR)).toHaveLength(0)
  })

  it('o POST tem o próprio limite de 90 s, mesmo depois de uma espera longa, e não se repete', async () => {
    const saude = respostaPresa()
    const { api } = abrir({ [SAUDE]: () => saude.espera, [CRIAR]: pendurada })
    await clicar()
    await passar(80_000)
    saude.liberar(200, { status: 'ok' })
    await passar(60_000)
    expect(api.enviados(CRIAR)).toHaveLength(1)
    expect(esperando()).toBeInTheDocument()
    await passar(31_000)
    expect(screen.getByRole('alert')).toHaveTextContent(/demorou demais/)
    await passar(200_000)
    expect(api.enviados(CRIAR)).toHaveLength(1)
  })

  it('troca a explicação quando o servidor acorda e para de contar o tempo', async () => {
    const saude = respostaPresa()
    const presa = respostaPresa()
    abrir({ [SAUDE]: () => saude.espera, [CRIAR]: () => presa.espera })
    await clicar()
    await passar(2900)
    expect(quadro().getByRole('status')).toHaveTextContent('Criando os dados fictícios da sua visita.')
    await passar(200)
    const status = quadro().getByRole('status')
    expect(status).toHaveTextContent(/está acordando/)
    // O contador muda a cada segundo: dentro da região de status, o leitor de tela o repetiria sem parar.
    const contador = screen.getByText(/Acordando há/)
    expect(status).not.toContainElement(contador)
    expect(contador).toHaveAttribute('aria-hidden', 'true')

    saude.liberar(200, { status: 'ok' })
    await passar(10_000)
    expect(status).toHaveTextContent('Criando os dados fictícios da sua visita.')
    expect(screen.queryByText(/Acordando há/)).not.toBeInTheDocument()
    presa.liberar(201, VISITANTE)
    await passar(10)
    expect(estadoDaSessao().sessao).toEqual(VISITANTE)
  })
})

describe('foco e anúncios no quadro', () => {
  it('tem título, vem antes do formulário e é o primeiro na ordem do Tab', async () => {
    abrir()
    const alvo = await botao()
    expect(quadro().getByRole('heading', { level: 2, name: 'Conheça o CashFlow agora' })).toBeInTheDocument()
    await userEvent.tab()
    expect(alvo).toHaveFocus()
    await userEvent.tab()
    expect(screen.getByLabelText('E-mail')).toHaveFocus()
  })

  it('mantém o foco no botão na espera e na falha, e tira a falha antiga ao tentar de novo', async () => {
    const presa = respostaPresa()
    const { api } = abrir({ [CRIAR]: () => presa.espera })
    const alvo = await botao()
    const status = quadro().getByRole('status')
    expect(status).toBeEmptyDOMElement()

    act(() => alvo.focus())
    await userEvent.keyboard('{Enter}')
    expect(esperando()).toBe(alvo)
    expect(alvo).toHaveFocus()
    expect(alvo).toBeEnabled()
    expect(status).toHaveTextContent('Criando os dados fictícios da sua visita.')

    presa.liberar(500, { detail: 'Falha interna.' })
    await quadro().findByRole('alert')
    expect(alvo).toHaveFocus()
    expect(alvo).toHaveAccessibleName('Entrar como visitante')
    expect(status).toBeEmptyDOMElement()

    const segunda = respostaPresa()
    api.rotas[CRIAR] = () => segunda.espera
    await userEvent.keyboard(' ')
    await waitFor(() => expect(screen.queryByRole('alert')).not.toBeInTheDocument())
    segunda.liberar(201, VISITANTE)
    await painel()
  })

  it('não envia o formulário nem acusa campos vazios', async () => {
    const { api } = abrir({ [CRIAR]: () => [500] })
    await userEvent.click(await botao())
    await quadro().findByRole('alert')
    expect(screen.getAllByRole('alert')).toHaveLength(1)
    expect(screen.getByLabelText('E-mail')).not.toBeInvalid()
    expect(api.enviados(LOGIN)).toHaveLength(0)
  })
})
