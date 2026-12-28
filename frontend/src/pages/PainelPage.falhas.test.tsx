import { act, screen, waitFor } from '@testing-library/react'
import userEvent from '../test/usuario'
import { beforeEach, describe, expect, it } from 'vitest'
import { queryClient } from '../api/queryClient'
import { estadoDaSessao, iniciarSessao } from '../api/sessao'
import { ANA, BIA, PADARIA, pagina, respostaPresa, resumo, type Resposta, type Rotas } from '../test/api'
import { respirar, semRede } from '../test/importacao'
import { abrirPainel, bloco, BLOCOS, blocosNaTela, COM_REPETICAO, RESUMO, TRANSACOES } from '../test/painel'

beforeEach(() => {
  iniciarSessao(ANA)
  window.location.hash = '#/?mes=2026-12'
})

/** Devolve as respostas boas depois de uma falha. */
const BOAS: Rotas = {
  [BLOCOS[0][1]]: () => [200, resumo()],
  [BLOCOS[1][1]]: () => [200, { mes: '2026-12', totalCentavos: 0, categorias: [] }],
  [BLOCOS[2][1]]: () => [200, { mes: '2026-12', estabelecimentos: [] }],
  [BLOCOS[3][1]]: () => [200, { meses: [] }],
  [BLOCOS[4][1]]: () => [200, []],
}
const CONTEUDO: Record<string, string | RegExp> = {
  [BLOCOS[0][0]]: 'Receitas',
  [BLOCOS[1][0]]: 'Nenhum gasto em dezembro de 2026.',
  [BLOCOS[2][0]]: 'Nenhum gasto em dezembro de 2026.',
  [BLOCOS[3][0]]: 'Nenhuma transação nos 12 meses até dezembro de 2026.',
  [BLOCOS[4][0]]: 'Nenhum orçamento em dezembro de 2026.',
}
const todas = (resposta: () => Resposta | Promise<Resposta>): Rotas =>
  Object.fromEntries(BLOCOS.map(([, rota]) => [rota, resposta]))

describe('um bloco com falha', () => {
  it.each(BLOCOS)('deveManterOsOutrosESeRecuperarSozinho: %s', async (nome, rota) => {
    const api = abrirPainel({ [rota]: () => [500, { detail: 'Erro inesperado.' }] })
    await blocosNaTela()
    expect(await bloco(nome).findByRole('alert', undefined, COM_REPETICAO)).toHaveTextContent('Erro inesperado.')
    expect(screen.getAllByRole('alert')).toHaveLength(1)
    for (const [outro] of BLOCOS.filter(([titulo]) => titulo !== nome)) {
      expect(bloco(outro).getByText(CONTEUDO[outro]!)).toBeInTheDocument()
    }

    api.pedidos.length = 0
    api.rotas[rota] = BOAS[rota]!
    await userEvent.click(bloco(nome).getByRole('button', { name: 'Tentar de novo' }))
    expect(await bloco(nome).findByText(CONTEUDO[nome]!)).toBeInTheDocument()
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
    expect(api.pedidos.map((pedido) => pedido.rota)).toEqual([rota])
  })
})

it('deveMostrarOsBlocosQuandoSoAPerguntaSeHaTransacoesFalha', async () => {
  const api = abrirPainel({ [TRANSACOES]: () => [500, { detail: 'Erro inesperado.' }] })
  await waitFor(() => expect(api.enviados(TRANSACOES)).toHaveLength(2), COM_REPETICAO)
  await blocosNaTela()
  await act(respirar)
  for (const [nome] of BLOCOS) expect(bloco(nome).getByText(CONTEUDO[nome]!)).toBeInTheDocument()
  expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  expect(screen.queryByText('Nenhuma transação ainda')).not.toBeInTheDocument()
})

it('deveAvisarEmCadaBlocoSemRedeEDeixarTrocarDeMes', async () => {
  const api = abrirPainel({ ...todas(semRede), [TRANSACOES]: semRede })
  await waitFor(() => expect(screen.getAllByRole('alert')).toHaveLength(BLOCOS.length), COM_REPETICAO)
  for (const [nome] of BLOCOS) {
    expect(bloco(nome).getByRole('alert')).toHaveTextContent('Não foi possível falar com o servidor.')
  }

  Object.assign(api.rotas, BOAS)
  await userEvent.click(bloco('Resumo do mês').getByRole('button', { name: 'Tentar de novo' }))
  expect(await bloco('Resumo do mês').findByText('Receitas')).toBeInTheDocument()
  expect(screen.getAllByRole('alert')).toHaveLength(BLOCOS.length - 1)

  await userEvent.click(screen.getByRole('button', { name: 'Mês anterior' }))
  expect(await bloco('Gastos por categoria').findByText('Nenhum gasto em novembro de 2026.')).toBeInTheDocument()
  await waitFor(() => expect(screen.queryByRole('alert')).not.toBeInTheDocument())
})

it('deveManterOAvisoEOFocoEnquantoTentaDeNovoSemNadaNaTela', async () => {
  const presa = respostaPresa()
  const api = abrirPainel({ [RESUMO]: () => [403, { detail: 'Recusado.' }] })
  await blocosNaTela()
  await bloco('Resumo do mês').findByRole('alert')
  api.rotas[RESUMO] = () => presa.espera
  await userEvent.click(bloco('Resumo do mês').getByRole('button', { name: 'Tentar de novo' }))
  const tentando = await bloco('Resumo do mês').findByRole('button', { name: 'Tentando…' })
  expect(tentando).toHaveFocus()
  expect(bloco('Resumo do mês').getByRole('alert')).toHaveTextContent('Recusado.')
  expect(bloco('Resumo do mês').queryByText('Carregando…')).not.toBeInTheDocument()
  // Outro clique durante a tentativa não pede de novo.
  await userEvent.click(tentando)
  expect(api.enviados(RESUMO)).toHaveLength(2)

  await act(async () => presa.liberar(200, resumo()))
  expect(await bloco('Resumo do mês').findByText('Receitas')).toBeInTheDocument()
  expect(bloco('Resumo do mês').queryByRole('alert')).not.toBeInTheDocument()
  expect(screen.getByRole('region', { name: 'Resumo do mês' })).toHaveFocus()
})

it('deveManterOFocoNoBotaoQuandoATentativaFalhaDeNovo', async () => {
  const api = abrirPainel({ [RESUMO]: () => [403, { detail: 'Recusado.' }] })
  await blocosNaTela()
  await bloco('Resumo do mês').findByRole('alert')
  api.rotas[RESUMO] = () => [403, { detail: 'Recusado outra vez.' }]
  await userEvent.click(bloco('Resumo do mês').getByRole('button', { name: 'Tentar de novo' }))
  expect(await bloco('Resumo do mês').findByText('Recusado outra vez.')).toBeInTheDocument()
  expect(bloco('Resumo do mês').getByRole('button', { name: 'Tentar de novo' })).toHaveFocus()
})

it('naoDeveMostrarEmOutroMesAFalhaDoAnterior', async () => {
  const presa = respostaPresa()
  const api = abrirPainel({ [RESUMO]: () => [403, { detail: 'Recusado.' }] })
  await blocosNaTela()
  await bloco('Resumo do mês').findByRole('alert')
  api.rotas[RESUMO] = () => presa.espera
  await userEvent.click(screen.getByRole('button', { name: 'Mês anterior' }))
  expect(await bloco('Resumo do mês').findByText('Carregando…')).toBeInTheDocument()
  expect(bloco('Resumo do mês').queryByRole('alert')).not.toBeInTheDocument()
})

it('deveMostrarOTextoDaApiQuandoUmRelatorioEsgotaOTempo', async () => {
  const detail = 'A operação demorou demais e foi cancelada, sem alterar nada. Tente de novo mais tarde.'
  abrirPainel({ [RESUMO]: () => [503, { detail }] })
  await blocosNaTela()
  expect(await bloco('Resumo do mês').findByRole('alert', undefined, COM_REPETICAO)).toHaveTextContent(detail)
  expect(screen.queryByText(/servidor está acordando/i)).not.toBeInTheDocument()
})

describe('enquanto não se sabe se há transações', () => {
  const vazio = () => [200, resumo({ receitasCentavos: 0, despesasCentavos: 0, saldoCentavos: 0 })] as Resposta

  it('deveBuscarTudoSemMostrarBlocosNemOAvisoDeMesVazio', async () => {
    const presa = respostaPresa()
    const api = abrirPainel({ [TRANSACOES]: () => presa.espera, [RESUMO]: vazio })
    for (const [, rota] of BLOCOS) await waitFor(() => expect(api.enviados(rota)).toHaveLength(1))
    await act(respirar)
    expect(screen.getByText('Carregando…', { ignore: '[hidden] *' })).toBeInTheDocument()
    for (const [name] of BLOCOS) expect(screen.queryByRole('region', { name })).not.toBeInTheDocument()
    expect(screen.getByText(/Nenhuma transação em dezembro de 2026/)).not.toBeVisible()

    await act(async () => presa.liberar(200, pagina([PADARIA])))
    await blocosNaTela()
    expect(screen.getByText(/Nenhuma transação em dezembro de 2026/)).toBeVisible()
    // Os blocos já tinham os dados: nada é pedido de novo.
    for (const [, rota] of BLOCOS) expect(api.enviados(rota)).toHaveLength(1)
  })

  it('deveIrDiretoAoComecoQuandoNaoHaNenhuma', async () => {
    const presa = respostaPresa()
    abrirPainel({ [TRANSACOES]: () => presa.espera, [RESUMO]: vazio })
    await act(respirar)
    await act(async () => presa.liberar(200, pagina([])))
    expect(await screen.findByText('Nenhuma transação ainda')).toBeVisible()
    expect(screen.queryByText(/Nenhuma transação em dezembro/)).not.toBeInTheDocument()
  })

  it('naoDeveEsconderOsBlocosDeNovoQuandoRepeteAPerguntaQueFalhou', async () => {
    const presa = respostaPresa()
    const api = abrirPainel({ [TRANSACOES]: () => [403, { detail: 'Recusado.' }] })
    await blocosNaTela()
    api.rotas[TRANSACOES] = () => presa.espera
    act(() => void queryClient.refetchQueries({ queryKey: ['transacoes'] }))
    await waitFor(() => expect(api.enviados(TRANSACOES)).toHaveLength(2))
    await act(respirar)
    for (const [name] of BLOCOS) expect(screen.getByRole('region', { name })).toBeVisible()
  })
})

it('deveManterOsNumerosQueJaEstavamNaTelaQuandoSoAAtualizacaoFalha', async () => {
  const api = abrirPainel()
  await blocosNaTela()
  await bloco('Resumo do mês').findByText(/1\.120,00/)
  api.rotas[RESUMO] = () => [403, { detail: 'Recusado.' }]
  await act(() => queryClient.invalidateQueries({ queryKey: ['relatorios'] }))
  expect(await bloco('Resumo do mês').findByRole('alert')).toHaveTextContent('Recusado.')
  expect(bloco('Resumo do mês').getByText(/1\.120,00/)).toBeInTheDocument()

  const presa = respostaPresa()
  api.rotas[RESUMO] = () => presa.espera
  await userEvent.click(bloco('Resumo do mês').getByRole('button', { name: 'Tentar de novo' }))
  expect(await bloco('Resumo do mês').findByRole('button', { name: 'Tentando…' })).toHaveAttribute('aria-disabled', 'true')
  await act(async () => presa.liberar(200, resumo({ despesasCentavos: 5_500 })))
  expect(await bloco('Resumo do mês').findByText(/55,00/)).toBeInTheDocument()
  expect(screen.queryByRole('alert')).not.toBeInTheDocument()
})

describe('sessão', () => {
  const RECUSA: Resposta = [401, { detail: 'Token ausente, inválido ou expirado.' }]

  it.each(BLOCOS)('deveIrAoLoginUmaVezQuandoOTokenERecusadoEm: %s', async (_, rota) => {
    abrirPainel({ [rota]: () => RECUSA })
    expect(await screen.findByText(/Sua sessão expirou/)).toBeInTheDocument()
    expect(estadoDaSessao().sessao).toBeNull()
    await act(respirar)
    expect(queryClient.getQueryCache().getAll()).toHaveLength(0)
    expect(screen.queryByText('Ana')).not.toBeInTheDocument()
  })

  it('deveMostrarUmAvisoSoQuandoTudoResponde401', async () => {
    abrirPainel({ ...todas(() => RECUSA), [TRANSACOES]: () => RECUSA })
    expect(await screen.findByText(/Sua sessão expirou/)).toBeInTheDocument()
    await act(respirar)
    expect(screen.getAllByText(/Sua sessão expirou/)).toHaveLength(1)
    expect(window.location.hash).toBe('#/entrar')
  })

  it('naoDeveMostrarNumerosDoUsuarioAnterior', async () => {
    const daBia = respostaPresa()
    const api = abrirPainel({
      'POST /api/auth/login': () => [200, BIA],
      [RESUMO]: ({ autorizacao }) =>
        autorizacao === 'Bearer token-a' ? [200, resumo({ despesasCentavos: 77_700 })] : daBia.espera,
    })
    expect(await screen.findByText(/777,00/)).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Sair' }))
    await userEvent.type(await screen.findByLabelText('E-mail'), 'bia@exemplo.com')
    await userEvent.type(screen.getByLabelText('Senha'), 'senha-ficticia{Enter}')
    expect(await screen.findByText('Bia')).toBeInTheDocument()
    await blocosNaTela()
    expect(bloco('Resumo do mês').getByText('Carregando…')).toBeInTheDocument()
    expect(screen.queryByText(/777,00/)).not.toBeInTheDocument()

    await act(async () => daBia.liberar(200, resumo({ despesasCentavos: 33_300 })))
    expect(await screen.findByText(/333,00/)).toBeInTheDocument()
    expect(api.enviados(RESUMO).at(-1)?.autorizacao).toBe('Bearer token-b')
  })

  it('deveIgnorarONumeroAtrasadoDoUsuarioAnterior', async () => {
    const daAna = respostaPresa()
    const api = abrirPainel({
      'POST /api/auth/login': () => [200, BIA],
      [RESUMO]: ({ autorizacao }) =>
        autorizacao === 'Bearer token-a' ? daAna.espera : [200, resumo({ despesasCentavos: 33_300 })],
    })
    await waitFor(() => expect(api.enviados(RESUMO)).toHaveLength(1))
    act(() => iniciarSessao(BIA))
    act(() => void queryClient.refetchQueries())
    await act(async () => {
      daAna.liberar(200, resumo({ despesasCentavos: 77_700 }))
      await respirar()
    })
    expect(screen.queryByText(/777,00/)).not.toBeInTheDocument()
  })
})
