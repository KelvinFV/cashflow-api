import { act, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { queryClient } from '../api/queryClient'
import { iniciarSessao } from '../api/sessao'
import type { Conta } from '../api/tipos'
import { ANA, BANCO, BIA, respostaPresa } from '../test/api'
import {
  abrir,
  ANALISE,
  CARTAO,
  clicar,
  escolher,
  extrato,
  irAteColunas,
  irAtePrevia,
  linha,
  previa,
  PREVIA,
  respirar,
  titulo,
} from '../test/importacao'

const ANALISAR = 'POST /api/importacoes/analise'
const PREVER = 'POST /api/importacoes/previa'
const GRAVAR = 'POST /api/importacoes'
const OUTRA: Conta = { ...BANCO, id: 8, nome: 'Carteira' }
const conta = () => screen.findByLabelText('Conta deste extrato')

beforeEach(() => {
  iniciarSessao(ANA)
  window.location.hash = '#/importar'
})

/** Para na prévia a caminho, com a conta Banco escolhida entre duas. */
async function pedirPreviaPresa() {
  const presa = respostaPresa()
  const api = abrir({ 'GET /api/contas': () => [200, [BANCO, CARTAO]], [PREVER]: () => presa.espera })
  await userEvent.selectOptions(await conta(), 'Banco')
  await irAteColunas()
  await clicar('Ver a prévia')
  await screen.findByRole('button', { name: 'Conferindo…' })
  await waitFor(() => expect(api.enviados(PREVER)).toHaveLength(1))
  return { api, presa }
}

const sinalDaPrevia = () =>
  vi.mocked(fetch).mock.calls.find(([url]) => String(url).endsWith('/importacoes/previa'))?.[1]?.signal

describe('com a prévia a caminho', () => {
  it('deveCancelarAoVoltarEIgnorarARespostaAtrasada', async () => {
    const { presa } = await pedirPreviaPresa()
    await clicar('Voltar')
    expect(sinalDaPrevia()?.aborted).toBe(true)
    presa.liberar(200, PREVIA)
    await respirar()
    expect(await titulo('Escolha a conta e o arquivo')).toBeInTheDocument()
    await clicar('Continuar')
    expect(await screen.findByRole('button', { name: 'Ver a prévia' })).toBeInTheDocument()
  })

  it('devePreverSoComAContaNova', async () => {
    const { api, presa } = await pedirPreviaPresa()
    await clicar('Voltar')
    await userEvent.selectOptions(await conta(), 'Cartão')
    api.rotas[PREVER] = () => [200, previa([linha(77)])]
    await clicar('Continuar')
    await clicar('Ver a prévia')
    presa.liberar(200, PREVIA)
    await titulo('Confira antes de importar')
    await respirar()
    expect(screen.getByText('Cartão')).toBeInTheDocument()
    expect(screen.getAllByRole('checkbox')).toHaveLength(1)
    expect(screen.getByRole('checkbox', { name: /linha 77,/ })).toBeInTheDocument()
    expect(api.enviados(PREVER).map(({ partes }) => (partes?.dados as { contaId: number }).contaId)).toEqual([5, 6])
  })

  it('deveIgnorarARespostaDoLayoutAntigo', async () => {
    const { api, presa } = await pedirPreviaPresa()
    await userEvent.click(screen.getByRole('checkbox', { name: /Inverter o sinal/ }))
    expect(await screen.findByRole('button', { name: 'Ver a prévia' })).toBeInTheDocument()
    presa.liberar(200, PREVIA)
    await respirar()
    expect(await titulo('Diga o que é cada coluna')).toBeInTheDocument()
    api.rotas[PREVER] = () => [200, PREVIA]
    await clicar('Ver a prévia')
    await titulo('Confira antes de importar')
    expect(api.enviados(PREVER)[1]?.partes?.dados).toMatchObject({ layout: { inverterSinal: true } })
  })

  it('deveIgnorarARespostaDoArquivoAntigo', async () => {
    const { presa } = await pedirPreviaPresa()
    await clicar('Voltar')
    await escolher(extrato('novo.csv'))
    await titulo('Diga o que é cada coluna')
    presa.liberar(200, PREVIA)
    await respirar()
    expect(await titulo('Diga o que é cada coluna')).toBeInTheDocument()
    expect(screen.getByText('novo.csv')).toBeInTheDocument()
  })

  it('deveIgnorarAFalhaAtrasada', async () => {
    const { presa } = await pedirPreviaPresa()
    await clicar('Voltar')
    presa.liberar(500, { detail: 'Falhou tarde.' })
    await respirar()
    expect(screen.queryByText('Falhou tarde.')).not.toBeInTheDocument()
  })

  it('deveCancelarAoSairDaTela', async () => {
    const { presa } = await pedirPreviaPresa()
    await userEvent.click(screen.getByRole('link', { name: 'Transações' }))
    await screen.findByText('Padaria')
    expect(sinalDaPrevia()?.aborted).toBe(true)
    presa.liberar(200, PREVIA)
    await respirar()
    expect(screen.getByText('Padaria')).toBeInTheDocument()
  })
})

it('deveGravarUmaVezSoComCliqueDuplo', async () => {
  const presa = respostaPresa()
  const api = abrir({ [GRAVAR]: () => presa.espera })
  await irAtePrevia()
  const importar = screen.getByRole('button', { name: 'Importar 2 transações' })
  // Os dois cliques antes de a tela se redesenhar.
  act(() => {
    importar.click()
    importar.click()
  })
  await userEvent.click(await screen.findByRole('button', { name: 'Importando…' }))
  presa.liberar(201, { gravadas: 2, duplicadas: 1, erros: 1, ignoradas: 0 })
  await titulo('2 transações importadas')
  expect(api.enviados(GRAVAR)).toHaveLength(1)
})

describe('conta apagada em outra aba', () => {
  /** A lista de contas se atualiza sem a conta Banco. */
  async function apagarBanco(api: ReturnType<typeof abrir>, restantes: Conta[]) {
    api.rotas['GET /api/contas'] = () => [200, restantes]
    await act(() => queryClient.invalidateQueries({ queryKey: ['contas'] }))
  }

  it('devePedirOutraContaSemPerderOArquivo', async () => {
    const api = abrir()
    await irAtePrevia()
    await apagarBanco(api, [CARTAO])
    await titulo('Escolha a conta e o arquivo')
    expect(await conta()).toHaveAccessibleDescription(/não existe mais/)
    expect(await conta()).toHaveFocus()
    expect(await conta()).toHaveValue('')
    expect(screen.getByText('extrato.csv')).toBeInTheDocument()
  })

  it.each([
    { sobraram: 'uma conta', restantes: [CARTAO] },
    { sobraram: 'duas contas', restantes: [CARTAO, OUTRA] },
  ])('deveDescartarAPreviaACaminhoQuando sobraram $sobraram', async ({ restantes }) => {
    const { api, presa } = await pedirPreviaPresa()
    await apagarBanco(api, restantes)
    await titulo('Escolha a conta e o arquivo')
    presa.liberar(200, PREVIA)
    await respirar()
    expect(await titulo('Escolha a conta e o arquivo')).toBeInTheDocument()
    expect(await conta()).toHaveAccessibleDescription(/não existe mais/)
    expect(await conta()).toHaveValue('')
  })

  it('naoDeveEscolherOutraContaSozinhaQuandoAAnaliseTermina', async () => {
    const presa = respostaPresa()
    const api = abrir({ 'GET /api/contas': () => [200, [BANCO, CARTAO]], [ANALISAR]: () => presa.espera })
    await userEvent.selectOptions(await conta(), 'Banco')
    await escolher()
    await apagarBanco(api, [CARTAO])
    expect(await conta()).toHaveAccessibleDescription(/não existe mais/)
    presa.liberar(200, ANALISE)
    await screen.findByRole('button', { name: 'Continuar' })
    expect(await conta()).toHaveValue('')
  })

  it('deveMostrarOResultadoSeAContaSomeDuranteAGravacao', async () => {
    const presa = respostaPresa()
    const api = abrir({ [GRAVAR]: () => presa.espera })
    await irAtePrevia()
    await clicar('Importar 2 transações')
    await apagarBanco(api, [CARTAO])
    presa.liberar(201, { gravadas: 2, duplicadas: 1, erros: 1, ignoradas: 0 })
    expect(await titulo('2 transações importadas')).toBeInTheDocument()
  })
})

describe('troca de usuário sem sair da tela', () => {
  it.each([
    { espera: 'a análise', rota: ANALISAR, resposta: ANALISE, ir: () => escolher() },
    {
      espera: 'a prévia',
      rota: PREVER,
      resposta: PREVIA,
      ir: async () => {
        await irAteColunas()
        await clicar('Ver a prévia')
      },
    },
    {
      espera: 'a gravação',
      rota: GRAVAR,
      resposta: { gravadas: 2, duplicadas: 1, erros: 1, ignoradas: 0 },
      ir: async () => {
        await irAtePrevia()
        await clicar('Importar 2 transações')
      },
    },
  ])('naoDeveMostrarABiaOQueAAnaEsperava com $espera a caminho', async ({ rota, resposta, ir }) => {
    const presa = respostaPresa()
    const api = abrir({ [rota]: () => presa.espera })
    await ir()
    await waitFor(() => expect(api.enviados(rota)).toHaveLength(1))
    api.rotas['GET /api/contas'] = () => [200, [CARTAO]]
    act(() => iniciarSessao(BIA))
    presa.liberar(200, resposta)
    await respirar()
    expect(await titulo('Escolha a conta e o arquivo')).toBeInTheDocument()
    expect(await conta()).toHaveDisplayValue('Cartão')
    expect(screen.queryByText('extrato.csv')).not.toBeInTheDocument()
    expect(api.enviados('GET /api/contas').at(-1)?.autorizacao).toBe('Bearer token-b')
  })
})
