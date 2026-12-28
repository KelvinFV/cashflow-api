import { act, render, screen, waitFor, within } from '@testing-library/react'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { App } from '../App'
import { queryClient } from '../api/queryClient'
import { estadoDaSessao, iniciarSessao } from '../api/sessao'
import type { Autenticacao } from '../api/tipos'
import { ANA, PADARIA, pagina, respostaPresa, simularApi, VISITANTE, type Resposta, type Rotas } from '../test/api'
import userEvent from '../test/usuario'

const CRIAR = 'POST /api/auth/visitante'
const LOGIN = 'POST /api/auth/login'
const TRANSACOES = 'GET /api/transacoes'
const CHAVE = 'cashflow.sessao'
const OUTRO: Autenticacao = { ...VISITANTE, token: 'token-w', usuario: { ...VISITANTE.usuario, id: 4 } }
const DA_VISITA = { ...PADARIA, descricao: 'Mercado Fictício' }
const DA_ANA = { ...PADARIA, id: 30, descricao: 'Padaria da Ana' }
const titulo = (name: string) => screen.findByRole('heading', { level: 1, name })
const faixa = () => screen.queryByRole('complementary', { name: 'Sobre esta visita' })
const entregar = () => act(() => new Promise((resolver) => setTimeout(resolver, 50)))

function abrir(rotas: Rotas = {}, tela = '#/') {
  const api = simularApi({
    'GET /api/saude': () => [200, { status: 'ok' }],
    'GET /api/importacoes/perfis': () => [200, []],
    [CRIAR]: () => [201, OUTRO],
    [LOGIN]: () => [200, ANA],
    ...rotas,
  })
  window.location.hash = tela
  render(<App />)
  return api
}

async function entrarComoAna() {
  await userEvent.type(await screen.findByLabelText('E-mail'), 'ana@exemplo.com')
  await userEvent.type(screen.getByLabelText('Senha'), 'senha-ficticia{Enter}')
}

beforeEach(() => {
  vi.stubEnv('VITE_DEMO', 'true')
})

describe('sessão guardada no navegador', () => {
  /** O módulo lê o sessionStorage ao carregar, como em uma página recarregada. */
  async function recarregarCom(salva: unknown) {
    sessionStorage.setItem(CHAVE, JSON.stringify(salva))
    vi.resetModules()
    return import('../api/sessao')
  }

  it('de antes da demonstração, sem o campo visitante, continua valendo como cadastro próprio', async () => {
    const { id, nome, email } = ANA.usuario
    const antiga = { ...ANA, usuario: { id, nome, email } }
    const { estadoDaSessao: estado, expirarSessao } = await recarregarCom(antiga)
    expect(estado().sessao).toEqual(antiga)
    expirarSessao(ANA.token)
    expect(estado()).toEqual({ sessao: null, expirou: 'sessao' })
  })

  it('de um visitante continua sendo uma visita', async () => {
    const { estadoDaSessao: estado, expirarSessao } = await recarregarCom(VISITANTE)
    expect(estado().sessao).toEqual(VISITANTE)
    expirarSessao(VISITANTE.token)
    expect(estado()).toEqual({ sessao: null, expirou: 'visita' })
  })

  it('sem o campo visitante, a tela não mostra a faixa nem os exemplos', async () => {
    const { id, nome, email } = ANA.usuario
    iniciarSessao({ ...ANA, usuario: { id, nome, email } } as Autenticacao)
    abrir({}, '#/importar')
    await screen.findByLabelText('Arquivo do extrato')
    expect(faixa()).not.toBeInTheDocument()
    expect(screen.queryByRole('list', { name: 'Arquivos de exemplo' })).not.toBeInTheDocument()
  })
})

describe('visita vencida', () => {
  it('limpa tudo, explica uma vez e a explicação some quando a pessoa entra', async () => {
    iniciarSessao(VISITANTE)
    const api = abrir({ [TRANSACOES]: () => [401, { detail: 'Token expirado.' }] }, '#/transacoes')
    expect(await screen.findByText(/Sua visita terminou/)).toBeInTheDocument()
    expect(sessionStorage).toHaveLength(0)
    expect(queryClient.getQueryCache().getAll()).toHaveLength(0)

    api.rotas[TRANSACOES] = () => [200, pagina([DA_ANA])]
    await entrarComoAna()
    await titulo('Painel')
    await userEvent.click(screen.getByRole('button', { name: 'Sair' }))
    await titulo('Entrar')
    expect(screen.queryByText(/terminou|expirou/)).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Entrar como visitante' })).toBeInTheDocument()
  })

  it('também oferece outra visita na tela Criar cadastro', async () => {
    iniciarSessao(VISITANTE)
    const api = abrir({ [TRANSACOES]: () => [401, { detail: 'Token expirado.' }] }, '#/transacoes')
    await screen.findByText(/Sua visita terminou/)
    api.rotas[TRANSACOES] = () => [200, pagina([DA_VISITA])]
    await userEvent.click(screen.getByRole('link', { name: 'Criar cadastro' }))
    await titulo('Criar cadastro')
    await userEvent.click(screen.getByRole('button', { name: 'Começar outra visita' }))
    await titulo('Painel')
    expect(estadoDaSessao().sessao).toEqual(OUTRO)
  })

  it('para quem tem cadastro, o texto e o botão não falam em visita encerrada', async () => {
    iniciarSessao(ANA)
    abrir({ [TRANSACOES]: () => [401, { detail: 'Token expirado.' }] }, '#/transacoes')
    expect(await screen.findByText(/Sua sessão expirou/)).toBeInTheDocument()
    expect(screen.queryByText(/Sua visita terminou/)).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Entrar como visitante' })).toBeInTheDocument()
  })

  it.each<[string, Resposta]>([
    ['401', [401, { detail: 'Token expirado.' }]],
    ['200', [200, pagina([DA_VISITA])]],
  ])('um %s atrasado da visita não atinge o cadastro próprio', async (_, resposta) => {
    const daVisita = respostaPresa()
    iniciarSessao(VISITANTE)
    abrir(
      {
        [TRANSACOES]: ({ autorizacao }) =>
          autorizacao === 'Bearer token-v' ? daVisita.espera : [200, pagina([DA_ANA])],
      },
      '#/transacoes',
    )
    await userEvent.click(await screen.findByRole('link', { name: 'Criar meu cadastro' }))
    await userEvent.click(await screen.findByRole('link', { name: 'Entrar' }))
    await entrarComoAna()
    await titulo('Painel')
    await userEvent.click(screen.getByRole('link', { name: 'Transações' }))
    await screen.findByText('Padaria da Ana')

    daVisita.liberar(...resposta)
    await entregar()
    expect(estadoDaSessao()).toEqual({ sessao: ANA, expirou: null })
    expect(screen.getByText('Padaria da Ana')).toBeInTheDocument()
    expect(screen.queryByText('Mercado Fictício')).not.toBeInTheDocument()
  })
})

describe('duas abas', () => {
  async function comOutraAba(teste: (outra: BroadcastChannel, recebidas: unknown[]) => Promise<void>) {
    const outra = new BroadcastChannel(CHAVE)
    const recebidas: unknown[] = []
    outra.onmessage = ({ data }) => recebidas.push(data)
    try {
      await teste(outra, recebidas)
    } finally {
      outra.close()
    }
  }

  it('sair em uma encerra a mesma visita na outra, sem dizer que ela venceu', () =>
    comOutraAba(async (outra) => {
      iniciarSessao(VISITANTE)
      abrir()
      await titulo('Painel')
      outra.postMessage(VISITANTE.usuario.id)
      await titulo('Entrar')
      expect(screen.queryByText(/terminou|expirou/)).not.toBeInTheDocument()
    }))

  it('sair de uma visita não encerra a visita de outra pessoa', () =>
    comOutraAba(async (outra) => {
      iniciarSessao(VISITANTE)
      abrir()
      await titulo('Painel')
      outra.postMessage(OUTRO.usuario.id)
      await entregar()
      expect(estadoDaSessao().sessao).toEqual(VISITANTE)
    }))

  it('começar ou trocar de sessão nesta aba não derruba a visita da outra', () =>
    comOutraAba(async (_, recebidas) => {
      iniciarSessao(VISITANTE)
      iniciarSessao(ANA)
      await entregar()
      expect(recebidas).toEqual([])
    }))

  it('se a outra aba sai com a tela Entrar aberta, o convite para visitar volta', () =>
    comOutraAba(async (outra) => {
      iniciarSessao(VISITANTE)
      abrir({}, '#/entrar')
      await screen.findByText(/Sua visita continua aberta/)
      outra.postMessage(VISITANTE.usuario.id)
      await userEvent.click(await screen.findByRole('button', { name: 'Entrar como visitante' }))
      await titulo('Painel')
      expect(estadoDaSessao().sessao).toEqual(OUTRO)
    }))
})

describe('trocar de sessão', () => {
  it('sai da visita e começa outra, que não vê os dados da primeira', async () => {
    const daSegunda = respostaPresa()
    iniciarSessao(VISITANTE)
    const api = abrir(
      {
        [TRANSACOES]: ({ autorizacao }) =>
          autorizacao === 'Bearer token-v' ? [200, pagina([DA_VISITA])] : daSegunda.espera,
      },
      '#/transacoes',
    )
    await screen.findByText('Mercado Fictício')
    await userEvent.click(screen.getByRole('button', { name: 'Sair' }))
    await titulo('Entrar')
    expect(sessionStorage).toHaveLength(0)

    await userEvent.click(screen.getByRole('button', { name: 'Entrar como visitante' }))
    await userEvent.click(await screen.findByRole('link', { name: 'Transações' }))
    await titulo('Transações')
    await waitFor(() => expect(api.enviados(TRANSACOES).at(-1)?.autorizacao).toBe('Bearer token-w'))
    expect(screen.queryByText('Mercado Fictício')).not.toBeInTheDocument()
  })

  it('da visita para o cadastro próprio, sem levar dados em cache', async () => {
    const daAna = respostaPresa()
    iniciarSessao(VISITANTE)
    const api = abrir(
      {
        [TRANSACOES]: ({ autorizacao }) =>
          autorizacao === 'Bearer token-v' ? [200, pagina([DA_VISITA])] : daAna.espera,
      },
      '#/transacoes',
    )
    await screen.findByText('Mercado Fictício')
    await userEvent.click(screen.getByRole('link', { name: 'Criar meu cadastro' }))
    await userEvent.click(await screen.findByRole('link', { name: 'Entrar' }))
    await entrarComoAna()
    await userEvent.click(await screen.findByRole('link', { name: 'Transações' }))
    await titulo('Transações')
    expect(screen.queryByText('Mercado Fictício')).not.toBeInTheDocument()
    expect(faixa()).not.toBeInTheDocument()
    expect(api.enviados(LOGIN)[0]?.autorizacao).toBeNull()
    expect(sessionStorage.getItem(CHAVE)).not.toContain('token-v')

    daAna.liberar(200, pagina([DA_ANA]))
    expect(await screen.findByText('Padaria da Ana')).toBeInTheDocument()
  })

  it.each<[string, Resposta]>([
    ['senha errada', [401, { detail: 'E-mail ou senha inválidos.' }]],
    ['limite de tentativas', [429, { detail: 'Muitas tentativas.' }]],
  ])('%s no login não encerra a visita aberta', async (_, resposta) => {
    iniciarSessao(VISITANTE)
    abrir({ [LOGIN]: () => resposta }, '#/entrar')
    await entrarComoAna()
    expect(await screen.findByRole('alert')).toHaveTextContent(String((resposta[1] as { detail: string }).detail))
    await userEvent.click(screen.getByRole('link', { name: 'Voltar para a visita' }))
    await titulo('Painel')
    expect(estadoDaSessao().sessao).toEqual(VISITANTE)
    expect(faixa()).toBeInTheDocument()
  })

  it('volta para a visita com os dados que ela já tinha', async () => {
    iniciarSessao(VISITANTE)
    const api = abrir({ [TRANSACOES]: () => [200, pagina([DA_VISITA])] }, '#/transacoes')
    await screen.findByText('Mercado Fictício')
    await userEvent.click(screen.getByRole('link', { name: 'Criar meu cadastro' }))
    await userEvent.click(await screen.findByRole('link', { name: 'Voltar para a visita' }))
    await titulo('Painel')
    await userEvent.click(screen.getByRole('link', { name: 'Transações' }))
    expect(await screen.findByText('Mercado Fictício')).toBeInTheDocument()
    expect(api.enviados(CRIAR)).toHaveLength(0)
  })

  it('quem tem cadastro não alcança as telas Entrar e Criar cadastro', async () => {
    iniciarSessao(ANA)
    abrir({}, '#/cadastro')
    await titulo('Painel')
    expect(screen.queryByText(/Sua visita continua aberta/)).not.toBeInTheDocument()
  })
})

describe('faixa da visita', () => {
  const PAGINAS = [
    ['#/', 'Painel'],
    ['#/transacoes', 'Transações'],
    ['#/orcamentos', 'Orçamentos'],
    ['#/metas', 'Metas'],
    ['#/importar', 'Importar'],
    ['#/contas', 'Contas'],
    ['#/categorias', 'Categorias'],
    ['#/regras', 'Regras'],
  ] as const

  it.each(PAGINAS)('em %s aparece para o visitante, com o caminho para o cadastro', async (tela, nome) => {
    iniciarSessao(VISITANTE)
    abrir({}, tela)
    await titulo(nome)
    const aviso = faixa()
    expect(aviso).toHaveTextContent('Estes dados são fictícios e somem quando você sai ou depois de um tempo. Não importe um extrato real.')
    expect(within(aviso!).getByRole('link', { name: 'Criar meu cadastro' })).toHaveAttribute('href', '#/cadastro')
    // Fora do main: "Pular para o conteúdo" também pula a faixa.
    expect(screen.getByRole('main')).not.toContainElement(aviso)
  })

  it.each(PAGINAS)('em %s não aparece para quem tem cadastro', async (tela, nome) => {
    iniciarSessao(ANA)
    abrir({}, tela)
    await titulo(nome)
    expect(faixa()).not.toBeInTheDocument()
  })

  it('não aparece nas telas de acesso', async () => {
    iniciarSessao(VISITANTE)
    abrir({}, '#/entrar')
    await titulo('Entrar')
    expect(faixa()).not.toBeInTheDocument()
  })
})

describe('sem VITE_DEMO', () => {
  beforeEach(() => {
    vi.stubEnv('VITE_DEMO', '')
  })

  it.each(['#/entrar', '#/cadastro'])('em %s não existe o convite, nem como título ou região', async (tela) => {
    abrir({}, tela)
    await screen.findByLabelText('E-mail')
    expect(screen.queryByRole('region')).not.toBeInTheDocument()
    expect(screen.queryByText(/visita|fictíci/i)).not.toBeInTheDocument()
  })

  it.each(['TRUE', '1', ' true', 'sim'])('só o valor exato "true" liga, e não %j', async (valor) => {
    vi.stubEnv('VITE_DEMO', valor)
    abrir({}, '#/entrar')
    await screen.findByLabelText('E-mail')
    expect(screen.queryByRole('button', { name: /visitante/ })).not.toBeInTheDocument()
  })

  it('uma visita já aberta funciona até vencer', async () => {
    iniciarSessao(VISITANTE)
    const api = abrir()
    await titulo('Painel')
    expect(faixa()).toBeInTheDocument()
    await userEvent.click(screen.getByRole('link', { name: 'Importar' }))
    expect(await screen.findByRole('list', { name: 'Arquivos de exemplo' })).toBeInTheDocument()

    await userEvent.click(screen.getByRole('link', { name: 'Criar meu cadastro' }))
    await userEvent.click(await screen.findByRole('link', { name: 'Voltar para a visita' }))
    await titulo('Painel')

    api.rotas[TRANSACOES] = () => [401, { detail: 'Token expirado.' }]
    await userEvent.click(screen.getByRole('link', { name: 'Transações' }))
    expect(await screen.findByText(/Sua visita terminou/)).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /visita/ })).not.toBeInTheDocument()
  })
})
