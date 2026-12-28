import { act, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { queryClient } from '../api/queryClient'
import { iniciarSessao } from '../api/sessao'
import type { AnaliseCsv, Perfil } from '../api/tipos'
import { ANA, respostaPresa, type Rotas } from '../test/api'
import {
  abrir,
  analisado,
  ANALISE,
  CARTAO,
  clicar,
  escolher,
  extrato,
  fixado,
  irAteColunas,
  irAtePrevia,
  LAYOUT,
  PERFIL,
  PREVIA,
  recusa,
  respirar,
  semRede,
  titulo,
} from '../test/importacao'

const ANALISAR = 'POST /api/importacoes/analise'
const PREVER = 'POST /api/importacoes/previa'
const PERFIS = '/api/importacoes/perfis'
/** O que a API lê com vírgula. */
const COM_VIRGULA: AnaliseCsv = {
  ...ANALISE,
  colunas: ['Dia', 'Texto', 'Total'],
  sugestao: { ...LAYOUT, separador: 'VIRGULA', decimal: 'PONTO' },
}
const POR_VIRGULA: Perfil = {
  id: 9,
  nome: 'Por vírgula',
  layout: { ...LAYOUT, separador: 'VIRGULA', colunaDescricao: 2, colunaValor: 1 },
  cabecalho: COM_VIRGULA.colunas,
}
const separador = () => screen.getByLabelText('O que separa as colunas')
const cabecalho = () => screen.getByLabelText(/A primeira linha tem os nomes/)
const relendo = () => screen.queryByText('Relendo o arquivo…', { selector: 'p' })
const terminar = () => waitFor(() => expect(relendo()).not.toBeInTheDocument())
const sinais = () =>
  vi.mocked(fetch).mock.calls.filter(([url]) => String(url).endsWith('/analise')).map(([, opcoes]) => opcoes?.signal)

beforeEach(() => {
  iniciarSessao(ANA)
  window.location.hash = '#/importar'
})

/** A primeira análise responde na hora; a releitura fica presa. */
async function relerPreso(rotas: Rotas = {}) {
  const presa = respostaPresa()
  const api = abrir({ [ANALISAR]: (pedido) => (fixado(pedido) ? presa.espera : [200, ANALISE]), ...rotas })
  await irAteColunas()
  await userEvent.selectOptions(separador(), 'VIRGULA')
  await waitFor(() => expect(api.enviados(ANALISAR)).toHaveLength(2))
  return { api, presa }
}

describe('releitura do arquivo', () => {
  it('deveMostrarQueEstaRelendoETravarSoOQueVaiMudar', async () => {
    const { api, presa } = await relerPreso()
    expect(relendo()).toBeInTheDocument()
    expect(screen.getAllByRole('status').some((regiao) => regiao.textContent === 'Relendo o arquivo…')).toBe(true)
    expect(screen.getByRole('region', { name: 'Começo do arquivo' })).toHaveAttribute('aria-busy', 'true')
    expect(separador()).toHaveValue('VIRGULA')
    expect(separador()).toHaveFocus()
    expect(screen.getByLabelText('Data')).toBeDisabled()
    await clicar('Ver a prévia')
    expect(api.enviados(PREVER)).toHaveLength(0)
    separador().focus()

    presa.liberar(200, COM_VIRGULA)
    expect(await screen.findByRole('columnheader', { name: /Dia/ })).toBeInTheDocument()
    expect(screen.getAllByRole('status').some((r) => r.textContent === 'Arquivo relido, com 3 colunas.')).toBe(true)
    expect(separador()).toHaveFocus()
    expect(screen.getByLabelText('Data')).toBeEnabled()
    await clicar('Ver a prévia')
    await titulo('Confira antes de importar')
    expect(api.enviados(PREVER)[0]?.partes?.dados).toEqual({ contaId: 5, layout: COM_VIRGULA.sugestao })
  })

  it('deveEnviarOMesmoArquivoComOQueFoiFixado', async () => {
    const api = abrir()
    await irAteColunas()
    await userEvent.click(cabecalho())
    await terminar()
    await userEvent.selectOptions(separador(), 'VIRGULA')
    await terminar()
    // O cabeçalho que a pessoa fixou continua fixo ao trocar o separador.
    expect(api.enviados(ANALISAR).map(({ partes }) => partes?.dados)).toEqual([
      undefined,
      { separador: 'PONTO_E_VIRGULA', temCabecalho: false },
      { separador: 'VIRGULA', temCabecalho: false },
    ])
    expect(await api.enviados(ANALISAR)[2]?.partes?.arquivo.text()).toBe(await extrato().text())
  })

  it('deveCancelarAAnteriorEIgnorarARespostaAtrasada', async () => {
    const { api, presa } = await relerPreso()
    api.rotas[ANALISAR] = (pedido) => [200, analisado(pedido, { ...COM_VIRGULA, colunas: ['Novo', 'B', 'C'] })]
    await userEvent.click(cabecalho())
    expect(await screen.findByRole('columnheader', { name: /Novo/ })).toBeInTheDocument()
    expect(api.enviados(ANALISAR)[2]?.partes?.dados).toEqual({ separador: 'VIRGULA', temCabecalho: false })
    expect(sinais()[1]?.aborted).toBe(true)
    presa.liberar(200, COM_VIRGULA)
    await respirar()
    expect(screen.getByRole('columnheader', { name: /Novo/ })).toBeInTheDocument()
    expect(cabecalho()).not.toBeChecked()
  })

  it.each([
    { saida: 'voltar', sair: () => clicar('Voltar') },
    {
      saida: 'a conta sumir',
      sair: async (api: ReturnType<typeof abrir>) => {
        api.rotas['GET /api/contas'] = () => [200, [CARTAO]]
        await act(() => queryClient.invalidateQueries({ queryKey: ['contas'] }))
      },
    },
  ])('deveCancelarAo $saida', async ({ sair }) => {
    const { api, presa } = await relerPreso()
    await sair(api)
    await titulo('Escolha a conta e o arquivo')
    await waitFor(() => expect(sinais()[1]?.aborted).toBe(true))
    presa.liberar(200, COM_VIRGULA)
    await respirar()
    const conta = await screen.findByLabelText('Conta deste extrato')
    await userEvent.selectOptions(conta, within(conta).getAllByRole('option').at(-1)!)
    await clicar('Continuar')
    expect(await screen.findByRole('columnheader', { name: /Histórico/ })).toBeInTheDocument()
    expect(separador()).toHaveValue('PONTO_E_VIRGULA')
  })

  it('deveIgnorarAReleituraDoArquivoAnterior', async () => {
    const { presa } = await relerPreso()
    await clicar('Voltar')
    await escolher(extrato('novo.csv'))
    await titulo('Diga o que é cada coluna')
    presa.liberar(200, COM_VIRGULA)
    await respirar()
    expect(screen.getByRole('columnheader', { name: /Histórico/ })).toBeInTheDocument()
  })

  it.each([
    { caso: 'falta de rede', falha: semRede, mensagem: /Não foi possível falar com o servidor/ },
    { caso: 'servidor ocupado', falha: () => [503, { detail: 'Servidor ocupado.' }] as [number, unknown], mensagem: /Servidor ocupado\./ },
    { caso: 'erro no arquivo', falha: () => recusa('arquivo', 'Sem linhas de dados.'), mensagem: /Sem linhas de dados\./ },
  ])('deveManterTudoETentarDeNovoDepoisDe $caso', async ({ falha, mensagem }) => {
    const api = abrir({ [ANALISAR]: (pedido) => (fixado(pedido) ? falha() : [200, ANALISE]) })
    await irAtePrevia()
    await userEvent.click(screen.getByRole('checkbox', { name: /linha 2,/ }))
    await clicar('Voltar')
    await userEvent.selectOptions(separador(), 'VIRGULA')
    expect(await screen.findByRole('alert')).toHaveTextContent(mensagem)
    expect(await titulo('Diga o que é cada coluna')).toBeInTheDocument()
    expect(separador()).toHaveValue('PONTO_E_VIRGULA')
    expect(screen.getByLabelText('Descrição')).toHaveDisplayValue('Histórico')

    // A prévia e as marcações também continuam valendo.
    await clicar('Ver a prévia')
    expect(await screen.findByRole('checkbox', { name: /linha 2,/ })).not.toBeChecked()
    expect(api.enviados(PREVER)).toHaveLength(1)
    await clicar('Voltar')
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()

    await userEvent.selectOptions(separador(), 'VIRGULA')
    await screen.findByRole('alert')
    api.rotas[ANALISAR] = () => [200, COM_VIRGULA]
    await clicar('Tentar de novo')
    expect(await screen.findByRole('columnheader', { name: /Dia/ })).toBeInTheDocument()
    expect(screen.getByRole('region', { name: 'Começo do arquivo' })).toHaveFocus()
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
    expect(api.enviados(ANALISAR).at(-1)?.partes?.dados).toEqual({ separador: 'VIRGULA', temCabecalho: null })
  })

  it('deveManterAsColunasEscolhidasAoMudarSoOCabecalho', async () => {
    abrir()
    await irAteColunas()
    await userEvent.selectOptions(screen.getByLabelText('Descrição'), 'Valor')
    await userEvent.selectOptions(screen.getByLabelText('Valor'), 'Histórico')
    await userEvent.click(cabecalho())
    await terminar()
    expect(cabecalho()).not.toBeChecked()
    expect(screen.getByLabelText('Descrição')).toHaveValue('2')
    expect(screen.getByLabelText('Valor')).toHaveValue('1')
  })

  it('deveCancelarAPreviaACaminho', async () => {
    const presa = respostaPresa()
    abrir({ [PREVER]: () => presa.espera })
    await irAteColunas()
    await clicar('Ver a prévia')
    await screen.findByRole('button', { name: 'Conferindo…' })
    await userEvent.click(cabecalho())
    presa.liberar(200, PREVIA)
    await respirar()
    expect(await titulo('Diga o que é cada coluna')).toBeInTheDocument()
  })
})

describe('perfis e releitura', () => {
  const comPerfil = (rotas: Rotas = {}) =>
    abrir({
      [`GET ${PERFIS}`]: () => [200, [PERFIL, POR_VIRGULA]],
      [ANALISAR]: (pedido) => [200, fixado(pedido)?.separador === 'VIRGULA' ? COM_VIRGULA : ANALISE],
      ...rotas,
    })

  it('deveRelerComOSeparadorDoPerfilEVoltarASugestaoSemOutraChamada', async () => {
    const api = comPerfil()
    await irAteColunas()
    await userEvent.selectOptions(await screen.findByLabelText('Perfil salvo'), 'Por vírgula')
    expect(await screen.findByText('Perfil “Por vírgula” aplicado.')).toBeInTheDocument()
    expect(api.enviados(ANALISAR)[1]?.partes?.dados).toEqual({ separador: 'VIRGULA', temCabecalho: true })
    expect(screen.getByLabelText('Descrição')).toHaveDisplayValue('Total')
    expect(screen.getByLabelText('Valor')).toHaveDisplayValue('Texto')

    await userEvent.selectOptions(screen.getByLabelText('Perfil salvo'), 'Nenhum, usar a sugestão')
    expect(screen.getByRole('columnheader', { name: /Histórico/ })).toBeInTheDocument()
    expect(separador()).toHaveValue('PONTO_E_VIRGULA')
    expect(api.enviados(ANALISAR)).toHaveLength(2)
  })

  it('deveManterOQueEstavaQuandoAReleituraDoPerfilFalha', async () => {
    const api = comPerfil({ [ANALISAR]: (pedido) => (fixado(pedido) ? [500] : [200, ANALISE]) })
    await irAteColunas()
    await userEvent.selectOptions(await screen.findByLabelText('Perfil salvo'), 'Por vírgula')
    expect(await screen.findByRole('alert')).toHaveTextContent(/tudo continua como estava/)
    expect(screen.getByLabelText('Perfil salvo')).toHaveDisplayValue('Nenhum, usar a sugestão')
    api.rotas[ANALISAR] = () => [200, COM_VIRGULA]
    await clicar('Tentar de novo')
    expect(await screen.findByText('Perfil “Por vírgula” aplicado.')).toBeInTheDocument()
  })

  it('deveAplicarOPerfilReconhecidoNaReleitura', async () => {
    comPerfil({
      [ANALISAR]: (pedido) => [200, fixado(pedido) ? { ...COM_VIRGULA, perfilId: 9 } : ANALISE],
      [`GET ${PERFIS}/9`]: () => [200, POR_VIRGULA],
    })
    await irAteColunas()
    await userEvent.selectOptions(separador(), 'VIRGULA')
    expect(await screen.findByText(/Usamos o perfil “Por vírgula”/)).toBeInTheDocument()
    expect(screen.getByLabelText('Descrição')).toHaveDisplayValue('Total')
  })

  it('naoDeveTrocarPeloPerfilOQueAPessoaJaEscolheu', async () => {
    comPerfil({
      [ANALISAR]: (pedido) => [200, analisado(pedido, { ...ANALISE, perfilId: fixado(pedido) ? 7 : null })],
      [`GET ${PERFIS}/7`]: () => [200, PERFIL],
    })
    await irAteColunas()
    await userEvent.selectOptions(screen.getByLabelText('Descrição'), 'Valor')
    await userEvent.click(cabecalho())
    await terminar()
    expect(screen.queryByText(/Usamos o perfil/)).not.toBeInTheDocument()
    expect(screen.getByLabelText('Descrição')).toHaveDisplayValue('Valor')
  })

  it('deveSalvarComOCabecalhoDaReleituraESemEleQuandoNaoHa', async () => {
    const api = comPerfil({ [`POST ${PERFIS}`]: () => [201, POR_VIRGULA] })
    await irAteColunas()
    await userEvent.selectOptions(separador(), 'VIRGULA')
    await screen.findByRole('columnheader', { name: /Dia/ })
    const salvar = async () => {
      await clicar(/Salvar estas escolhas/)
      await userEvent.type(within(screen.getByRole('dialog')).getByLabelText('Nome do perfil'), 'Novo{Enter}')
      await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
    }
    await salvar()
    api.rotas[ANALISAR] = (pedido) => [200, analisado(pedido, { ...COM_VIRGULA, colunas: ['Coluna 1', 'Coluna 2', 'Coluna 3'] })]
    await userEvent.click(cabecalho())
    await screen.findByRole('columnheader', { name: /Coluna 1/ })
    await salvar()
    const corpos = api.enviados(`POST ${PERFIS}`).map(({ corpo }) => corpo as Perfil)
    expect(corpos.map((corpo) => corpo.cabecalho)).toEqual([['Dia', 'Texto', 'Total'], null])
    expect(corpos.map(({ layout }) => layout.temCabecalho)).toEqual([true, false])
  })
})
