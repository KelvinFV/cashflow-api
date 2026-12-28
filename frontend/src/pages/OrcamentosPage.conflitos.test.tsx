import { act, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '../test/usuario'
import { beforeEach, describe, expect, it } from 'vitest'
import { queryClient } from '../api/queryClient'
import { iniciarSessao } from '../api/sessao'
import type { Categoria, Orcamento } from '../api/tipos'
import { App } from '../App'
import { ANA, LAZER, MERCADO, orcamento, respostaPresa, simularApi, type Rotas } from '../test/api'
import { recusa, respirar, semRede } from '../test/importacao'

const LISTAR = 'GET /api/orcamentos'
const CRIAR = 'POST /api/orcamentos'
const COPIAR = 'POST /api/orcamentos/copiar'
const DE_LAZER = orcamento({ id: 2, categoria: LAZER, gastoCentavos: 0, percentual: 0 })
const COM_REPETICAO = { timeout: 4000 }

let lista: Orcamento[]
let categorias: Categoria[]

beforeEach(() => {
  lista = [orcamento()]
  categorias = [LAZER, MERCADO]
  iniciarSessao(ANA)
  window.location.hash = '#/orcamentos?mes=2026-12'
})

const dialogo = () => within(screen.getByRole('dialog'))
const clicar = async (name: string) => userEvent.click(await screen.findByRole('button', { name }))
const novo = () => screen.getByRole('button', { name: 'Novo orçamento' })
const item = (nome: string) => screen.getByText(nome).closest('li')
const naoEncontrado = () => [404, { detail: 'Orçamento não encontrado.' }] as [number, unknown]

function abrir(rotas: Rotas = {}) {
  const api = simularApi({
    [LISTAR]: ({ url }) => [200, url.searchParams.get('mes') === '2026-12' ? lista : []],
    'GET /api/categorias': () => [200, categorias],
    ...rotas,
  })
  render(<App />)
  return api
}

async function preencherNovo(limite = '100') {
  await waitFor(() => expect(novo()).toBeEnabled())
  await clicar('Novo orçamento')
  await userEvent.selectOptions(dialogo().getByLabelText('Categoria'), 'Lazer')
  await userEvent.type(dialogo().getByLabelText('Limite em reais'), limite)
}

describe('criar', () => {
  it('deveMostrarO400NoCampoEAceitarACorrecao', async () => {
    const api = abrir({ [CRIAR]: () => recusa('limiteCentavos', 'Limite recusado.') })
    await preencherNovo()
    await userEvent.keyboard('{Enter}')
    const limite = dialogo().getByLabelText('Limite em reais')
    await waitFor(() => expect(limite).toHaveAccessibleDescription('Limite recusado.'))
    expect(limite).toHaveFocus()
    expect(dialogo().getByLabelText('Categoria')).toHaveDisplayValue('Lazer')

    api.rotas[CRIAR] = () => [201, DE_LAZER]
    await userEvent.keyboard('{Enter}')
    expect(await screen.findByText('Orçamento de Lazer criado.')).toBeInTheDocument()
    expect(api.enviados(CRIAR)).toHaveLength(2)
  })

  it('deveMostrarO400DoMesForaDosCampos', async () => {
    abrir({ [CRIAR]: () => recusa('mes', 'Use um mês entre 1900-01 e 2999-12.') })
    await preencherNovo()
    await userEvent.keyboard('{Enter}')
    expect(await dialogo().findByRole('alert')).toHaveTextContent('Use um mês entre 1900-01 e 2999-12.')
  })

  it('deveTirarDaEscolhaACategoriaQueGanhouOrcamentoEmOutraAba', async () => {
    const PETS = { id: 3, nome: 'Pets' }
    categorias = [LAZER, MERCADO, PETS]
    const api = abrir({
      [CRIAR]: () => {
        lista = [DE_LAZER, orcamento()]
        return [409, { detail: 'Já existe um orçamento dessa categoria neste mês.' }]
      },
    })
    await preencherNovo()
    await userEvent.keyboard('{Enter}')
    expect(await dialogo().findByRole('alert')).toHaveTextContent('Já existe um orçamento dessa categoria neste mês.')
    const categoria = dialogo().getByLabelText('Categoria')
    await waitFor(() =>
      expect(within(categoria).getAllByRole('option').map(({ textContent }) => textContent)).toEqual([
        'Escolha a categoria',
        'Pets',
      ]),
    )
    expect(categoria).toHaveDisplayValue('Escolha a categoria')
    expect(dialogo().getByLabelText('Limite em reais')).toHaveValue('100')

    // Sem escolher outra, nada é enviado com a categoria antiga.
    await userEvent.click(dialogo().getByRole('button', { name: 'Criar orçamento' }))
    expect(categoria).toHaveAccessibleDescription('Escolha a categoria.')
    expect(api.enviados(CRIAR)).toHaveLength(1)
  })

  it('deveAtualizarAsCategoriasNo404DaQueFoiApagadaEmOutraAba', async () => {
    abrir({
      [CRIAR]: () => {
        categorias = [MERCADO]
        return [404, { detail: 'Categoria não encontrada.' }]
      },
    })
    await preencherNovo()
    await userEvent.keyboard('{Enter}')
    expect(await dialogo().findByRole('alert')).toHaveTextContent('Categoria não encontrada.')
    await waitFor(() =>
      expect(within(dialogo().getByLabelText('Categoria')).queryByRole('option', { name: 'Lazer' })).toBeNull(),
    )
    await userEvent.click(dialogo().getByRole('button', { name: 'Cancelar' }))
    expect(novo()).toBeDisabled()
  })

  it('deveEnviarUmaVezNoCliqueDuploENaoFecharDuranteOEnvio', async () => {
    const presa = respostaPresa()
    const api = abrir({ [CRIAR]: () => presa.espera })
    await preencherNovo()
    await userEvent.dblClick(dialogo().getByRole('button', { name: 'Criar orçamento' }))
    expect(dialogo().getByRole('button', { name: 'Enviando…' })).toBeDisabled()
    expect(dialogo().getByRole('button', { name: 'Cancelar' })).toBeDisabled()
    screen.getByRole('dialog').dispatchEvent(new Event('cancel', { cancelable: true }))
    expect(screen.getByRole('dialog')).toBeInTheDocument()
    await act(async () => presa.liberar(201, DE_LAZER))
    expect(await screen.findByText('Orçamento de Lazer criado.')).toBeInTheDocument()
    expect(api.enviados(CRIAR)).toHaveLength(1)
  })

  it.each([
    ['0', 'O valor precisa ser maior que zero.'],
    ['', 'Informe o valor.'],
    ['-5', 'Digite o valor sem sinal.'],
    ['10.000.000.000,01', 'O valor não pode passar de R$ 10 bilhões.'],
    ['12.5', 'Use vírgula para os centavos, como 25,90 ou 1.234,56.'],
  ])('deveRecusarOLimite "%s" sem enviar', async (limite, mensagem) => {
    const api = abrir()
    await preencherNovo('1')
    await userEvent.clear(dialogo().getByLabelText('Limite em reais'))
    if (limite) await userEvent.type(dialogo().getByLabelText('Limite em reais'), limite)
    await userEvent.keyboard('{Enter}')
    expect(dialogo().getByLabelText('Limite em reais')).toHaveAccessibleDescription(mensagem)
    expect(api.enviados(CRIAR)).toHaveLength(0)
  })

  it.each([
    ['0,01', 1],
    ['10.000.000.000', 1_000_000_000_000],
  ])('deveAceitarOLimiteNaPontaDaFaixa: %s', async (limite, limiteCentavos) => {
    const api = abrir({ [CRIAR]: () => [201, { ...DE_LAZER, limiteCentavos }] })
    await preencherNovo(limite)
    await userEvent.keyboard('{Enter}')
    await screen.findByText('Orçamento de Lazer criado.')
    expect(api.enviados(CRIAR)[0]?.corpo).toEqual({ mes: '2026-12', categoriaId: 2, limiteCentavos })
  })
})

describe('teto de 5.000 orçamentos', () => {
  it('deveMostrarOTextoDaApiAoCriar', async () => {
    const detail = 'Você já tem 5.000 orçamentos, o máximo permitido. Exclua um para criar outro.'
    abrir({ [CRIAR]: () => [409, { detail }] })
    await preencherNovo()
    await userEvent.keyboard('{Enter}')
    expect(await dialogo().findByRole('alert')).toHaveTextContent(detail)
    expect(dialogo().getByLabelText('Limite em reais')).toHaveValue('100')
  })

  it('deveMostrarOTextoDaApiAoCopiar', async () => {
    const detail = 'A cópia passaria do máximo de 5.000 orçamentos por usuário, e nada foi copiado.'
    abrir({ [COPIAR]: () => [409, { detail }] })
    await clicar('Copiar de novembro de 2026')
    expect(await screen.findByRole('alert')).toHaveTextContent(detail)
  })
})

describe('orçamento apagado em outra aba', () => {
  it('deveTirarDaListaDepoisDo404AoMudarOLimite', async () => {
    abrir({
      'PUT /api/orcamentos/1': () => {
        lista = []
        return naoEncontrado()
      },
    })
    await clicar('Mudar limite de Mercado')
    await userEvent.keyboard('{Enter}')
    await userEvent.click(dialogo().getByRole('button', { name: 'Salvar' }))
    expect(await dialogo().findByRole('alert')).toHaveTextContent('Orçamento não encontrado.')
    expect(await screen.findByText('Nenhum orçamento em dezembro de 2026')).toBeInTheDocument()
    await userEvent.click(dialogo().getByRole('button', { name: 'Cancelar' }))
    // O botão que abriu o diálogo sumiu com a linha: o foco não pode se perder.
    await waitFor(() => expect(screen.getByRole('heading', { level: 1 })).toHaveFocus())
  })

  it('deveTirarDaListaDepoisDo404AoApagar', async () => {
    abrir({
      'DELETE /api/orcamentos/1': () => {
        lista = []
        return naoEncontrado()
      },
    })
    await clicar('Apagar orçamento de Mercado')
    await userEvent.click(dialogo().getByRole('button', { name: 'Apagar' }))
    expect(await dialogo().findByRole('alert')).toHaveTextContent('Orçamento não encontrado.')
    expect(await screen.findByText('Nenhum orçamento em dezembro de 2026')).toBeInTheDocument()
    expect(screen.queryByText('Orçamento apagado.')).not.toBeInTheDocument()
  })
})

describe('copiar do mês anterior', () => {
  it.each([
    [0, 'Nada para copiar: novembro de 2026 não tem orçamento que falte neste mês.'],
    [1, '1 orçamento copiado de novembro de 2026.'],
    [12, '12 orçamentos copiados de novembro de 2026.'],
  ])('deveDizerQuantosVieram: %i', async (copiados, mensagem) => {
    const api = abrir({
      [COPIAR]: () => {
        if (copiados > 0) lista = [DE_LAZER, orcamento()]
        return [200, { copiados }]
      },
    })
    await clicar('Copiar de novembro de 2026')
    expect(await screen.findByText(mensagem)).toBeInTheDocument()
    expect(screen.queryAllByText('Lazer')).toHaveLength(copiados > 0 ? 1 : 0)
    expect(api.enviados(LISTAR)).toHaveLength(2)
  })

  it('deveMostrarOQueFoiGravadoQuandoARespostaNaoChega', async () => {
    const api = abrir({
      [COPIAR]: () => {
        lista = [DE_LAZER, orcamento()]
        return semRede()
      },
    })
    await clicar('Copiar de novembro de 2026')
    expect(await screen.findByRole('alert')).toHaveTextContent(/não confirmou a alteração.*Confira a lista/)
    expect(await screen.findByText('Lazer')).toBeInTheDocument()

    // Repetir é seguro e troca o erro pelo resultado.
    api.rotas[COPIAR] = () => [200, { copiados: 0 }]
    await clicar('Copiar de novembro de 2026')
    expect(await screen.findByText(/^Nada para copiar/)).toBeInTheDocument()
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })

  it('deveCopiarUmaVezNoCliqueDuplo', async () => {
    const presa = respostaPresa()
    const api = abrir({ [COPIAR]: () => presa.espera })
    await userEvent.dblClick(await screen.findByRole('button', { name: 'Copiar de novembro de 2026' }))
    expect(screen.getByRole('button', { name: 'Copiando…' })).toBeDisabled()
    await act(async () => presa.liberar(200, { copiados: 2 }))
    expect(await screen.findByText(/2 orçamentos copiados/)).toBeInTheDocument()
    expect(api.enviados(COPIAR)).toHaveLength(1)
  })

  it('deveCopiarUmaVezQuandoOSegundoCliqueChegaAntesDaTelaMudar', async () => {
    const api = abrir({ [COPIAR]: () => [200, { copiados: 2 }] })
    const botao = await screen.findByRole('button', { name: 'Copiar de novembro de 2026' })
    // Dentro do mesmo act, o botão ainda não foi desativado no segundo clique.
    act(() => {
      botao.click()
      botao.click()
    })
    expect(await screen.findByText(/2 orçamentos copiados/)).toBeInTheDocument()
    expect(api.enviados(COPIAR)).toHaveLength(1)
  })

  it('naoDeveAvisarEmOutroMesUmaCopiaQueTerminouDepois', async () => {
    const presa = respostaPresa()
    const api = abrir({ [COPIAR]: () => presa.espera })
    await clicar('Copiar de novembro de 2026')
    await clicar('Mês anterior')
    await screen.findByText('Nenhum orçamento em novembro de 2026')
    lista = [DE_LAZER, orcamento()]
    await act(async () => {
      presa.liberar(200, { copiados: 1 })
      await respirar()
    })
    expect(screen.queryByText(/copiado/)).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Copiar de outubro de 2026' })).toBeEnabled()

    await clicar('Próximo mês')
    expect(await screen.findByText('Lazer')).toBeInTheDocument()
    expect(api.enviados(COPIAR).map(({ corpo }) => corpo)).toEqual([{ mes: '2026-12' }])
  })

  it('naoDeveOferecerCopiaNoPrimeiroMesDaFaixa', async () => {
    window.location.hash = '#/orcamentos?mes=1900-01'
    abrir()
    expect(await screen.findByText('Nenhum orçamento em janeiro de 1900')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /^Copiar/ })).not.toBeInTheDocument()
  })
})

describe('categorias', () => {
  it('deveMostrarOsOrcamentosQuandoSoAsCategoriasFalham', async () => {
    const api = abrir({ 'GET /api/categorias': () => [500, { detail: 'Erro inesperado.' }] })
    expect(await screen.findByRole('alert', undefined, COM_REPETICAO)).toHaveTextContent('Erro inesperado.')
    expect(item('Mercado')).toHaveTextContent('320,00')
    expect(novo()).toBeDisabled()
    expect(screen.queryByText(/Todas as categorias já têm/)).not.toBeInTheDocument()

    api.rotas['GET /api/categorias'] = () => [200, categorias]
    await clicar('Tentar de novo')
    await waitFor(() => expect(novo()).toBeEnabled())
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
    expect(api.enviados(LISTAR)).toHaveLength(1)
  })

  it('deveMostrarUmAvisoSoQuandoOsOrcamentosTambemFalham', async () => {
    const recusado = () => [403, { detail: 'Recusado.' }] as [number, unknown]
    const api = abrir({ [LISTAR]: recusado, 'GET /api/categorias': recusado })
    await screen.findAllByRole('alert')
    await act(respirar)
    expect(screen.getAllByRole('alert')).toHaveLength(1)

    api.rotas[LISTAR] = () => [200, lista]
    api.rotas['GET /api/categorias'] = () => [200, categorias]
    await clicar('Tentar de novo')
    expect(await screen.findByText('Mercado')).toBeInTheDocument()
    await waitFor(() => expect(novo()).toBeEnabled())
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })

  it('deveManterAListaComUmAvisoSoQuandoTudoFalhaAoAtualizar', async () => {
    const api = abrir()
    await screen.findByText('Mercado')
    await waitFor(() => expect(novo()).toBeEnabled())
    for (const rota of [LISTAR, 'GET /api/categorias']) api.rotas[rota] = () => [403, { detail: 'Recusado.' }]
    await act(() => queryClient.invalidateQueries())
    await screen.findAllByRole('alert')
    await act(respirar)
    expect(screen.getAllByRole('alert')).toHaveLength(1)
    expect(item('Mercado')).toHaveTextContent('320,00')
  })

  it('deveExplicarPorQueNaoDaParaCriarMaisNenhum', async () => {
    lista = [DE_LAZER, orcamento()]
    abrir()
    expect(await screen.findByText('Todas as categorias já têm orçamento neste mês.')).toBeInTheDocument()
    expect(novo()).toBeDisabled()
    await clicar('Mês anterior')
    await waitFor(() => expect(novo()).toBeEnabled())
    expect(screen.queryByText(/Todas as categorias já têm/)).not.toBeInTheDocument()
  })
})

describe('mudar de mês com o diálogo aberto', () => {
  it.each(['Novo orçamento', 'Mudar limite de Mercado', 'Apagar orçamento de Mercado'])(
    'deveFechar "%s" com o Voltar do navegador',
    async (botao) => {
      window.location.hash = '#/orcamentos?mes=2026-11'
      const api = abrir()
      await screen.findByText('Nenhum orçamento em novembro de 2026')
      await clicar('Próximo mês')
      await screen.findByText('Mercado')
      await waitFor(() => expect(novo()).toBeEnabled())
      await clicar(botao)
      expect(screen.getByRole('dialog')).toBeInTheDocument()

      await act(async () => window.history.back())
      expect(await screen.findByText('Nenhum orçamento em novembro de 2026')).toBeInTheDocument()
      expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
      await act(async () => window.history.forward())
      expect(await screen.findByText('Mercado')).toBeInTheDocument()
      expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
      expect(api.pedidos.filter(({ rota }) => !rota.startsWith('GET'))).toHaveLength(0)
    },
  )
})
