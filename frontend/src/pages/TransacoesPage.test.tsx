import { act, fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '../test/usuario'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { queryClient } from '../api/queryClient'
import { iniciarSessao } from '../api/sessao'
import type { Transacao } from '../api/tipos'
import { App } from '../App'
import { ANA, BANCO, LAZER, MERCADO, PADARIA, pagina, respostaPresa, simularApi } from '../test/api'
import { respirar } from '../test/importacao'

/** A consulta repete uma vez, após 1 s, antes de mostrar a falha. */
const COM_REPETICAO = { timeout: 4000 }

beforeEach(() => {
  iniciarSessao(ANA)
  window.location.hash = '#/transacoes'
})

const dialogo = () => within(screen.getByRole('dialog'))
const filtros = () => within(screen.getByRole('region', { name: 'Filtros' }))

describe('API fora do ar', () => {
  it('mostra um aviso só e se recupera ao tentar de novo', async () => {
    const api = simularApi()
    const { ...noAr } = api.rotas
    for (const rota of Object.keys(noAr)) api.rotas[rota] = () => Promise.reject(new TypeError('Failed to fetch'))
    render(<App />)

    expect(await screen.findByRole('alert', undefined, COM_REPETICAO)).toHaveTextContent(
      'Não foi possível falar com o servidor.',
    )
    await waitFor(() => expect(screen.getAllByRole('alert')).toHaveLength(1))
    expect(screen.getByRole('button', { name: 'Lançar transação' })).toBeDisabled()

    Object.assign(api.rotas, noAr)
    await userEvent.click(await screen.findByRole('button', { name: 'Tentar de novo' }, COM_REPETICAO))
    expect(await screen.findByText('Padaria')).toBeInTheDocument()
    await waitFor(() => expect(screen.queryByRole('alert')).not.toBeInTheDocument())
    expect(screen.getByRole('button', { name: 'Lançar transação' })).toBeEnabled()
  })

  it('mantém o aviso e o foco durante a tentativa e depois leva o foco ao título', async () => {
    const presa = respostaPresa()
    const api = simularApi()
    const { ...noAr } = api.rotas
    for (const rota of Object.keys(noAr)) api.rotas[rota] = () => [403, { detail: 'Recusado.' }]
    render(<App />)
    await waitFor(() => expect(screen.getAllByRole('alert')).toHaveLength(1))

    Object.assign(api.rotas, noAr, { 'GET /api/contas': () => presa.espera })
    await userEvent.click(await screen.findByRole('button', { name: 'Tentar de novo' }))
    expect(await screen.findByRole('button', { name: 'Tentando…' })).toHaveFocus()
    expect(screen.getByRole('alert')).toHaveTextContent('Recusado.')
    await act(async () => presa.liberar(200, [BANCO]))
    await waitFor(() => expect(screen.queryByRole('alert')).not.toBeInTheDocument())
    expect(screen.getByRole('heading', { level: 1 })).toHaveFocus()
  })

  it('mantém a lista já carregada, com um aviso só, quando tudo falha ao atualizar', async () => {
    const api = simularApi()
    render(<App />)
    await screen.findByText('Padaria')
    await waitFor(() => expect(screen.getByRole('button', { name: 'Lançar transação' })).toBeEnabled())
    const { ...noAr } = api.rotas
    for (const rota of Object.keys(noAr)) api.rotas[rota] = () => [403, { detail: 'Recusado.' }]
    await act(() => queryClient.invalidateQueries())
    await screen.findAllByRole('alert')
    await act(respirar)

    expect(screen.getAllByRole('alert')).toHaveLength(1)
    expect(screen.getByRole('alert')).toHaveTextContent('Recusado.')
    expect(screen.getByText('Padaria')).toBeInTheDocument()

    Object.assign(api.rotas, noAr)
    await userEvent.click(screen.getByRole('button', { name: 'Tentar de novo' }))
    await waitFor(() => expect(screen.queryByRole('alert')).not.toBeInTheDocument())
    expect(screen.getByText('Padaria')).toBeInTheDocument()
  })

  it('mostra as transações mesmo quando só as categorias falham', async () => {
    simularApi({ 'GET /api/categorias': () => [500, { detail: 'Erro inesperado.' }] })
    render(<App />)

    expect(await screen.findByRole('alert', undefined, COM_REPETICAO)).toHaveTextContent('Erro inesperado.')
    expect(screen.getByText('Padaria')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Editar Padaria' })).toBeDisabled()
  })
})

describe('filtros', () => {
  // Relógio falso só depois da primeira lista: o findBy do Testing Library depende do relógio real.
  async function abrirComRelogioFalso(api: ReturnType<typeof simularApi>) {
    render(<App />)
    await screen.findByText('Padaria')
    vi.useFakeTimers()
    api.pedidos.length = 0
  }
  const passar = (ms: number) => act(() => vi.advanceTimersByTimeAsync(ms))
  const mudar = (rotulo: string, value: string) =>
    fireEvent.change(filtros().getByLabelText(rotulo), { target: { value } })

  afterEach(() => {
    vi.useRealTimers()
  })

  it('faz uma requisição só, depois da pausa ao digitar', async () => {
    const api = simularApi()
    await abrirComRelogioFalso(api)
    for (const texto of ['p', 'pa', 'pad']) {
      mudar('Descrição', texto)
      await passar(300)
    }
    expect(api.pedidos).toHaveLength(0)

    await passar(50)
    expect(api.pedidos.map(({ url }) => url.search)).toEqual(['?texto=pad&pagina=0&tamanho=20'])
  })

  it('não chama a API com o período invertido e volta a chamar quando ele é corrigido', async () => {
    const api = simularApi()
    await abrirComRelogioFalso(api)
    mudar('De', '2026-02-10')
    mudar('Até', '2026-02-01')
    await passar(1000)

    expect(api.pedidos).toHaveLength(0)
    expect(filtros().getByLabelText('De')).toHaveAccessibleDescription('A data inicial não pode ser depois da final.')
    expect(screen.getByText('Confira o período para ver as transações')).toBeInTheDocument()
    expect(screen.queryByText('Padaria')).not.toBeInTheDocument()

    mudar('Até', '2026-02-28')
    await passar(350)
    expect(api.pedidos.map(({ url }) => url.search)).toEqual(['?de=2026-02-10&ate=2026-02-28&pagina=0&tamanho=20'])
    expect(filtros().getByLabelText('De')).toBeValid()
  })

  it('envia a conta e a categoria escolhidas, e troca categoriaId por semCategoria', async () => {
    const api = simularApi()
    await abrirComRelogioFalso(api)
    mudar('Conta', '5')
    await passar(0)
    mudar('Categoria', '2')
    await passar(0)
    mudar('Categoria', 'sem')
    await passar(0)

    expect(api.pedidos.map(({ url }) => Object.fromEntries(url.searchParams))).toEqual([
      { contaId: '5', pagina: '0', tamanho: '20' },
      { contaId: '5', categoriaId: '2', pagina: '0', tamanho: '20' },
      { contaId: '5', semCategoria: 'true', pagina: '0', tamanho: '20' },
    ])
  })

  it('limpa todos os filtros e volta à lista completa', async () => {
    const api = simularApi()
    await abrirComRelogioFalso(api)
    api.rotas['GET /api/transacoes'] = () => [200, pagina([])]
    mudar('Descrição', 'nada')
    mudar('De', '2026-01-01')
    mudar('Até', '2026-01-31')
    mudar('Conta', '5')
    mudar('Categoria', 'sem')
    await passar(350)
    expect(screen.getByText('Nenhuma transação com esses filtros')).toBeInTheDocument()

    api.pedidos.length = 0
    fireEvent.click(filtros().getByRole('button', { name: 'Limpar filtros' }))
    await passar(0)
    // Na hora, e sem nenhuma consulta com o texto ou as datas antigos. A lista completa ainda está em cache.
    expect(screen.getByText('Padaria')).toBeInTheDocument()
    await passar(350)
    expect(api.pedidos).toHaveLength(0)
    for (const rotulo of ['Descrição', 'De', 'Até', 'Conta', 'Categoria']) {
      expect(filtros().getByLabelText(rotulo)).toHaveValue('')
    }
    expect(screen.queryByRole('button', { name: 'Limpar filtros' })).not.toBeInTheDocument()
    expect(screen.getByText('Padaria')).toBeInTheDocument()
  })

  it('aplica um filtro escolhido logo depois de limpar', async () => {
    const api = simularApi()
    await abrirComRelogioFalso(api)
    mudar('Descrição', 'pad')
    await passar(350)
    fireEvent.click(filtros().getByRole('button', { name: 'Limpar filtros' }))
    mudar('Conta', '5')
    await passar(1000)
    expect(api.pedidos.at(-1)?.url.search).toBe('?contaId=5&pagina=0&tamanho=20')
  })

  it.each([
    ['De', '1899-12-31'],
    ['Até', '3000-01-01'],
  ])('recusa em "%s" a data %s sem chamar a API', async (rotulo, data) => {
    const api = simularApi()
    await abrirComRelogioFalso(api)
    mudar(rotulo, data)
    await passar(1000)

    expect(filtros().getByLabelText(rotulo)).toHaveAccessibleDescription(/entre 01\/01\/1900 e 31\/12\/2999/)
    expect(api.pedidos).toHaveLength(0)
  })
})

it('mantém o foco do teclado nos botões de página', async () => {
  const segunda = respostaPresa()
  const api = simularApi({
    'GET /api/transacoes': ({ url }) =>
      url.searchParams.get('pagina') === '0'
        ? [200, pagina([PADARIA], { totalItens: 21, totalPaginas: 2 })]
        : segunda.espera,
  })
  render(<App />)
  const proxima = await screen.findByRole('button', { name: 'Próxima' })
  await userEvent.click(proxima)
  expect(proxima).toHaveFocus()
  expect(proxima).toHaveAttribute('aria-disabled', 'true')
  await userEvent.keyboard('{Enter}')
  expect(api.enviados('GET /api/transacoes')).toHaveLength(2)

  // Na última página o botão também não some do teclado, só não faz nada.
  segunda.liberar(200, pagina([{ ...PADARIA, id: 10, descricao: 'Aluguel' }], { pagina: 1, totalItens: 21, totalPaginas: 2 }))
  await screen.findByText('Aluguel')
  await userEvent.keyboard('{Enter}')
  expect(proxima).toHaveFocus()
  expect(api.enviados('GET /api/transacoes')).toHaveLength(2)
})

describe('lançar', () => {
  async function abrirLancamento() {
    render(<App />)
    await screen.findByText('Padaria')
    await userEvent.click(screen.getByRole('button', { name: 'Lançar transação' }))
  }

  async function preencher(valor: string, tipo: 'Despesa' | 'Receita') {
    await userEvent.click(dialogo().getByLabelText(tipo))
    if (valor) await userEvent.type(dialogo().getByLabelText('Valor em reais'), valor)
    await userEvent.type(dialogo().getByLabelText('Descrição'), 'Teste')
    await userEvent.click(dialogo().getByRole('button', { name: 'Lançar' }))
  }

  it.each([
    ['Despesa', '1.234,56', -123456, 'Despesa lançada sem categoria.'],
    ['Despesa', '25,9', -2590, 'Despesa lançada sem categoria.'],
    ['Receita', '1.234,56', 123456, 'Receita lançada sem categoria.'],
    ['Receita', '0,07', 7, 'Receita lançada sem categoria.'],
  ] as const)('%s de %s vira %i centavos', async (tipo, valor, valorCentavos, mensagem) => {
    const api = simularApi({
      'POST /api/transacoes': ({ corpo }) => [201, { ...PADARIA, ...(corpo as Partial<Transacao>), categoria: null }],
    })
    await abrirLancamento()
    await preencher(valor, tipo)

    expect(await screen.findByText(mensagem)).toBeInTheDocument()
    expect(api.enviados('POST /api/transacoes').map(({ corpo }) => corpo)).toEqual([
      {
        contaId: 5,
        data: expect.stringMatching(/^\d{4}-\d{2}-\d{2}$/) as string,
        descricao: 'Teste',
        valorCentavos,
        // Automática: sem id, quem escolhe são as regras.
        categoriaId: null,
      },
    ])
  })

  it('envia a categoria escolhida à mão e a data digitada', async () => {
    const api = simularApi({ 'POST /api/transacoes': () => [201, { ...PADARIA, categoria: LAZER }] })
    await abrirLancamento()
    await userEvent.selectOptions(dialogo().getByLabelText('Categoria'), 'Lazer')
    fireEvent.change(dialogo().getByLabelText('Data'), { target: { value: '2026-01-31' } })
    await preencher('10', 'Despesa')

    expect(await screen.findByText('Despesa lançada em Lazer.')).toBeInTheDocument()
    expect(api.enviados('POST /api/transacoes')[0]?.corpo).toMatchObject({ categoriaId: 2, data: '2026-01-31' })
  })

  it.each(['', '0', '-5', '25.90', 'abc'])('não chama a API com o valor "%s"', async (valor) => {
    const api = simularApi()
    await abrirLancamento()
    await preencher(valor, 'Despesa')

    const campo = dialogo().getByLabelText('Valor em reais')
    expect(campo).toBeInvalid()
    expect(campo).toHaveFocus()
    expect(api.enviados('POST /api/transacoes')).toHaveLength(0)
  })

  it.each(['1899-12-31', '3000-01-01'])('não chama a API com a data %s', async (data) => {
    const api = simularApi()
    await abrirLancamento()
    fireEvent.change(dialogo().getByLabelText('Data'), { target: { value: data } })
    await preencher('10', 'Despesa')

    expect(dialogo().getByLabelText('Data')).toHaveAccessibleDescription(/entre 01\/01\/1900 e 31\/12\/2999/)
    expect(api.enviados('POST /api/transacoes')).toHaveLength(0)
  })

  it('sem resposta, pede para conferir e mostra na lista o que foi gravado', async () => {
    const api = simularApi()
    api.rotas['POST /api/transacoes'] = () => {
      // Gravou, mas a resposta se perdeu.
      api.rotas['GET /api/transacoes'] = () => [200, pagina([PADARIA, { ...PADARIA, id: 10, descricao: 'Teste' }])]
      return Promise.reject(new TypeError('Failed to fetch'))
    }
    await abrirLancamento()
    await preencher('10', 'Despesa')

    expect(await dialogo().findByRole('alert')).toHaveTextContent(/Confira a lista antes de tentar de novo/)
    expect(await screen.findByRole('cell', { name: 'Teste' })).toBeInTheDocument()
    expect(api.enviados('POST /api/transacoes')).toHaveLength(1)
  })

  it('fecha o diálogo mesmo se a lista demorar a recarregar', async () => {
    const api = simularApi()
    api.rotas['POST /api/transacoes'] = () => {
      api.rotas['GET /api/transacoes'] = () => new Promise(() => {})
      return [201, { ...PADARIA, categoria: null }]
    }
    await abrirLancamento()
    await preencher('10', 'Despesa')

    expect(await screen.findByText('Despesa lançada sem categoria.', undefined, { timeout: 4500 })).toBeInTheDocument()
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
  })

  it('tira dos seletores a conta e a categoria apagadas em outra aba', async () => {
    const carteira = { ...BANCO, id: 6, nome: 'Carteira' }
    const api = simularApi({ 'GET /api/contas': () => [200, [BANCO, carteira]] })
    api.rotas['POST /api/transacoes'] = () => {
      api.rotas['GET /api/contas'] = () => [200, [BANCO]]
      api.rotas['GET /api/categorias'] = () => [200, [MERCADO]]
      return [404, { detail: 'Conta não encontrada.' }]
    }
    await abrirLancamento()
    await userEvent.selectOptions(dialogo().getByLabelText('Conta'), 'Carteira')
    await userEvent.selectOptions(dialogo().getByLabelText('Categoria'), 'Lazer')
    await preencher('10', 'Despesa')

    expect(await dialogo().findByRole('alert')).toHaveTextContent('Conta não encontrada.')
    await waitFor(() => expect(dialogo().queryByRole('option', { name: 'Carteira' })).not.toBeInTheDocument())
    await waitFor(() => expect(dialogo().queryByRole('option', { name: 'Lazer' })).not.toBeInTheDocument())
    expect(dialogo().getByLabelText('Descrição')).toHaveValue('Teste')

    // O que foi apagado também não é enviado de novo.
    api.rotas['POST /api/transacoes'] = () => [201, PADARIA]
    await userEvent.click(dialogo().getByRole('button', { name: 'Lançar' }))
    expect(dialogo().getByLabelText('Conta')).toHaveAccessibleDescription('Informe a conta.')
    await userEvent.selectOptions(dialogo().getByLabelText('Conta'), 'Banco')
    await userEvent.click(dialogo().getByRole('button', { name: 'Lançar' }))
    await screen.findByText('Despesa lançada em Mercado.')
    expect(api.enviados('POST /api/transacoes')[1]?.corpo).toMatchObject({ contaId: 5, categoriaId: null })
  })

  it('exige escolher a conta quando há mais de uma', async () => {
    const api = simularApi({ 'GET /api/contas': () => [200, [BANCO, { ...BANCO, id: 6, nome: 'Carteira' }]] })
    await abrirLancamento()
    await preencher('10', 'Despesa')

    expect(dialogo().getByLabelText('Conta')).toHaveAccessibleDescription('Informe a conta.')
    expect(api.enviados('POST /api/transacoes')).toHaveLength(0)
  })
})

describe('editar', () => {
  async function editar(transacao: Transacao, resposta: Partial<Transacao>) {
    const api = simularApi({
      'GET /api/transacoes': () => [200, pagina([transacao])],
      'GET /api/transacoes/9': () => [200, transacao],
      'PUT /api/transacoes/9': () => [200, { ...transacao, ...resposta }],
    })
    render(<App />)
    await userEvent.click(await screen.findByRole('button', { name: 'Editar Padaria' }))
    return api
  }

  it('não oferece regra ao mudar para "Sem categoria"', async () => {
    const api = await editar(PADARIA, { categoria: null })
    await userEvent.selectOptions(dialogo().getByLabelText('Categoria'), 'Sem categoria')
    await userEvent.click(dialogo().getByRole('button', { name: 'Salvar' }))

    expect(await screen.findByText('Transação alterada.')).toBeInTheDocument()
    expect(api.enviados('PUT /api/transacoes/9')[0]?.corpo).toEqual({ descricao: 'Padaria', categoriaId: null })
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
  })

  it('mantém uma categoria que ainda não está na lista carregada', async () => {
    const nova = { id: 77, nome: 'Criada em outra aba' }
    const api = await editar({ ...PADARIA, categoria: nova }, {})
    expect(dialogo().getByLabelText('Categoria')).toHaveDisplayValue('Criada em outra aba')
    await userEvent.type(dialogo().getByLabelText('Descrição'), ' nova{Enter}')

    await screen.findByText('Transação alterada.')
    expect(api.enviados('PUT /api/transacoes/9')[0]?.corpo).toEqual({ descricao: 'Padaria nova', categoriaId: 77 })
  })

  it('sem mexer na categoria, envia a que está gravada agora, e não a da tela', async () => {
    const api = await editar(PADARIA, { categoria: LAZER })
    // A reaplicação trocou a categoria depois que a lista carregou.
    api.rotas['GET /api/transacoes/9'] = () => [200, { ...PADARIA, categoria: LAZER }]
    await userEvent.type(dialogo().getByLabelText('Descrição'), ' nova{Enter}')

    expect(await screen.findByText('Transação alterada.')).toBeInTheDocument()
    expect(api.enviados('PUT /api/transacoes/9')[0]?.corpo).toEqual({ descricao: 'Padaria nova', categoriaId: 2 })
    // A mudança não foi da pessoa: não cabe oferecer uma regra.
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
  })

  it('envia a categoria escolhida sem consultar a gravada, mesmo voltando à original', async () => {
    const api = await editar(PADARIA, {})
    await userEvent.selectOptions(dialogo().getByLabelText('Categoria'), 'Lazer')
    await userEvent.selectOptions(dialogo().getByLabelText('Categoria'), 'Mercado')
    await userEvent.click(dialogo().getByRole('button', { name: 'Salvar' }))

    await screen.findByText('Transação alterada.')
    expect(api.enviados('GET /api/transacoes/9')).toHaveLength(0)
    expect(api.enviados('PUT /api/transacoes/9')[0]?.corpo).toEqual({ descricao: 'Padaria', categoriaId: 1 })
  })

  it('não grava nada se não conseguir ler a categoria atual', async () => {
    const api = await editar(PADARIA, {})
    api.rotas['GET /api/transacoes/9'] = () => [500, { detail: 'Erro inesperado.' }]
    await userEvent.click(dialogo().getByRole('button', { name: 'Salvar' }))

    expect(await dialogo().findByRole('alert')).toHaveTextContent('Erro inesperado.')
    expect(api.enviados('PUT /api/transacoes/9')).toHaveLength(0)
  })

  it('tira do seletor a categoria escolhida que foi apagada em outra aba e volta à da transação', async () => {
    const api = await editar(PADARIA, {})
    api.rotas['PUT /api/transacoes/9'] = () => {
      api.rotas['GET /api/categorias'] = () => [200, [MERCADO]]
      return [404, { detail: 'Categoria não encontrada.' }]
    }
    await userEvent.selectOptions(dialogo().getByLabelText('Categoria'), 'Lazer')
    await userEvent.click(dialogo().getByRole('button', { name: 'Salvar' }))

    expect(await dialogo().findByRole('alert')).toHaveTextContent('Categoria não encontrada.')
    await waitFor(() => expect(dialogo().queryByRole('option', { name: 'Lazer' })).not.toBeInTheDocument())
    expect(dialogo().getByLabelText('Categoria')).toHaveDisplayValue('Mercado')
  })

  it('tira do seletor também a categoria atual da transação, se ela foi apagada', async () => {
    const api = await editar(PADARIA, {})
    api.rotas['PUT /api/transacoes/9'] = () => {
      api.rotas['GET /api/categorias'] = () => [200, [LAZER]]
      return [404, { detail: 'Categoria não encontrada.' }]
    }
    await userEvent.click(dialogo().getByRole('button', { name: 'Salvar' }))

    await dialogo().findByRole('alert')
    await waitFor(() => expect(dialogo().queryByRole('option', { name: 'Mercado' })).not.toBeInTheDocument())
    expect(dialogo().getByLabelText('Categoria')).toHaveDisplayValue('Sem categoria')
  })

  it('leva o foco para o diálogo novo quando só a reaplicação falha', async () => {
    const api = await editar(PADARIA, { categoria: LAZER })
    api.rotas['POST /api/regras'] = () => [201, { id: 3, texto: 'Padaria', prioridade: 100, categoria: LAZER }]
    api.rotas['POST /api/regras/reaplicar'] = () => [409, { detail: 'Já existe uma reaplicação.' }]
    await userEvent.selectOptions(dialogo().getByLabelText('Categoria'), 'Lazer')
    await userEvent.click(dialogo().getByRole('button', { name: 'Salvar' }))
    await userEvent.click(await screen.findByRole('checkbox'))
    await userEvent.click(dialogo().getByRole('button', { name: 'Criar regra' }))

    const novo = await screen.findByRole('dialog', { name: 'Regra criada, mas não reaplicada' })
    expect(novo).toContainElement(document.activeElement as HTMLElement)

    // Falhar de novo não tira o foco do botão.
    const repetir = within(novo).getByRole('button', { name: 'Reaplicar de novo' })
    await userEvent.click(repetir)
    await waitFor(() => expect(api.enviados('POST /api/regras/reaplicar')).toHaveLength(2))
    await waitFor(() => expect(repetir).toHaveAttribute('aria-disabled', 'false'))
    expect(repetir).toHaveFocus()
  })

  it('oferece a regra ao categorizar, e "Agora não" não cria nada', async () => {
    const api = await editar({ ...PADARIA, categoria: null }, { categoria: LAZER })
    await userEvent.selectOptions(dialogo().getByLabelText('Categoria'), 'Lazer')
    await userEvent.click(dialogo().getByRole('button', { name: 'Salvar' }))

    expect(await screen.findByRole('dialog', { name: 'Criar uma regra?' })).toBeInTheDocument()
    expect(dialogo().getByLabelText('Usar a categoria')).toHaveDisplayValue('Lazer')
    await userEvent.click(dialogo().getByRole('button', { name: 'Agora não' }))
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(screen.getByText('Transação alterada.')).toBeInTheDocument()
    expect(api.enviados('POST /api/regras')).toHaveLength(0)
  })
})

describe('apagar', () => {
  it('pede confirmação, e cancelar não chama a API', async () => {
    const api = simularApi()
    render(<App />)
    await userEvent.click(await screen.findByRole('button', { name: 'Apagar Padaria' }))
    expect(screen.getByRole('dialog', { name: 'Apagar transação' })).toHaveTextContent(
      /Apagar a despesa Padaria, de R\$\s25,90 em 10\/01\/2026\?/,
    )
    await userEvent.click(dialogo().getByRole('button', { name: 'Cancelar' }))

    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(screen.getByText('Padaria')).toBeInTheDocument()
    expect(api.enviados('DELETE /api/transacoes/9')).toHaveLength(0)
  })

  it('volta uma página ao apagar o último item da última', async () => {
    let apagada = false
    const api = simularApi({
      'GET /api/transacoes': ({ url }) => {
        const numero = Number(url.searchParams.get('pagina'))
        const totais = apagada ? { totalItens: 20, totalPaginas: 1 } : { totalItens: 21, totalPaginas: 2 }
        const itens = numero === 0 ? [{ ...PADARIA, id: 1, descricao: 'Aluguel' }] : apagada ? [] : [PADARIA]
        return [200, pagina(itens, { pagina: numero, ...totais })]
      },
      'DELETE /api/transacoes/9': () => {
        apagada = true
        return [204]
      },
    })
    render(<App />)
    await userEvent.click(await screen.findByRole('button', { name: 'Próxima' }))
    await userEvent.click(await screen.findByRole('button', { name: 'Apagar Padaria' }))
    await userEvent.click(dialogo().getByRole('button', { name: 'Apagar' }))

    expect(await screen.findByText('Transação apagada.')).toBeInTheDocument()
    expect(await screen.findByText('Aluguel')).toBeInTheDocument()
    expect(await screen.findByText('20 transações')).toBeInTheDocument()
    expect(screen.queryByText(/Nenhuma transação/)).not.toBeInTheDocument()
    expect(api.enviados('DELETE /api/transacoes/9')).toHaveLength(1)
  })
})

it('orienta a criar uma conta quando não há nenhuma', async () => {
  simularApi({ 'GET /api/contas': () => [200, []], 'GET /api/transacoes': () => [200, pagina([])] })
  render(<App />)

  expect(await screen.findByText('Comece criando uma conta')).toBeInTheDocument()
  expect(screen.getByRole('button', { name: 'Lançar transação' })).toBeDisabled()
  await userEvent.click(screen.getByRole('link', { name: 'Ir para Contas' }))
  expect(await screen.findByRole('heading', { name: 'Contas' })).toBeInTheDocument()
  expect(screen.getByText('Nenhuma conta ainda')).toBeInTheDocument()
})

it('mostra receita, despesa e falta de categoria por escrito', async () => {
  const salario = { ...PADARIA, id: 10, descricao: 'Salário', valorCentavos: 420000, categoria: null }
  simularApi({ 'GET /api/transacoes': () => [200, pagina([PADARIA, salario])] })
  render(<App />)

  const despesa = (await screen.findByText('Padaria')).closest('tr')
  expect(despesa).toHaveTextContent(/10\/01\/2026.*Banco.*Mercado.*−R\$\s25,90Despesa/)
  const receita = screen.getByText('Salário').closest('tr')
  expect(receita).toHaveTextContent(/Sem categoria.*\+R\$\s4\.200,00Receita/)
})
