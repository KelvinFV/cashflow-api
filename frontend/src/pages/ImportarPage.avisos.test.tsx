import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it } from 'vitest'
import { iniciarSessao } from '../api/sessao'
import type { Conta } from '../api/tipos'
import { ANA, BANCO, type Rotas } from '../test/api'
import {
  abrir,
  analisado,
  ANALISE,
  clicar,
  comAviso,
  comErro,
  duplicada,
  fixado,
  irAteColunas,
  irAtePrevia,
  LAYOUT,
  linha,
  PERFIL,
  previa,
  PREVIA,
  semRede,
  titulo,
} from '../test/importacao'

const ANALISAR = 'POST /api/importacoes/analise'
const PREVER = 'POST /api/importacoes/previa'
const GRAVAR = 'POST /api/importacoes'
const PERFIS = '/api/importacoes/perfis'
const FATURA: Conta = { ...BANCO, nome: 'Fatura', tipo: 'CARTAO' }
const caixa = (numero: number) => screen.getByRole('checkbox', { name: new RegExp(`linha ${numero},`) })
const inverter = () => screen.getByRole('checkbox', { name: /Inverter o sinal/ })
/** Com espaço comum no lugar do que a moeda usa. */
const totais = () => {
  const ler = (nome: string) => screen.getByText(nome).nextElementSibling?.textContent?.replace(/\s/g, ' ')
  return [ler('Entradas'), ler('Saídas')]
}

beforeEach(() => {
  iniciarSessao(ANA)
  window.location.hash = '#/importar'
})

describe('avisos da análise', () => {
  it('deveMostrarOsAvisosETrocaLosNaReleitura', async () => {
    const avisos = ['A coluna Tipo só tem D ou C.', 'Este formato ainda não é aceito.']
    abrir({ [ANALISAR]: (pedido) => [200, analisado(pedido, { ...ANALISE, avisos: fixado(pedido) ? [] : avisos })] })
    await irAteColunas()
    const regiao = screen.getByText('Atenção neste arquivo').closest<HTMLElement>('[role="status"]')!
    expect(within(regiao).getAllByRole('listitem').map((li) => li.textContent)).toEqual(avisos)
    await userEvent.click(screen.getByLabelText(/A primeira linha tem os nomes/))
    await waitFor(() => expect(regiao).toBeEmptyDOMElement())
  })
})

describe('linhas com aviso', () => {
  const COM_AVISOS = previa([linha(2), comAviso(3), linha(4), comAviso(5), duplicada(6), comErro(7)])
  const comAvisos = (rotas: Rotas = {}) => abrir({ [PREVER]: () => [200, COM_AVISOS], ...rotas })

  it('deveTrazeLasDesmarcadasComOAvisoVisivel', async () => {
    const api = comAvisos()
    await irAtePrevia()
    expect(caixa(2)).toBeChecked()
    expect(caixa(3)).not.toBeChecked()
    expect(caixa(3)).toBeEnabled()
    expect(caixa(3)).toHaveAccessibleDescription('Parece um saldo, e não uma transação.')
    expect(screen.getByRole('row', { name: /SALDO 3/ })).toHaveTextContent(/Parece um saldo.*não será importada/)
    expect(screen.getByText(/2 linhas com aviso vieram desmarcadas/)).toBeInTheDocument()
    expect(screen.getAllByRole('status').some((r) => r.textContent?.endsWith('1 linha com erro, 2 linhas com aviso.'))).toBe(true)

    await userEvent.click(caixa(3))
    await clicar('Importar 3 transações')
    await titulo('1 transação importada')
    expect(api.enviados(GRAVAR)[0]?.partes?.dados).toMatchObject({ ignorar: [5, 6] })
  })

  it('naoDeveMarcaLasComMarcarTodasNemDesfazerAEscolha', async () => {
    comAvisos()
    await irAtePrevia()
    await userEvent.click(caixa(2))
    await userEvent.click(caixa(3))
    await clicar('Marcar todas, menos com aviso')
    expect([2, 3, 4, 5].map((n) => (caixa(n) as HTMLInputElement).checked)).toEqual([true, true, true, false])
    await clicar('Desmarcar todas')
    expect([2, 3, 4, 5].map((n) => (caixa(n) as HTMLInputElement).checked)).toEqual([false, false, false, false])
  })

  it('deveFiltrarSoAsComAviso', async () => {
    comAvisos()
    await irAtePrevia()
    await clicar('2 Com aviso')
    expect(screen.getAllByRole('checkbox')).toHaveLength(2)
    expect(caixa(5)).toBeInTheDocument()
  })

  it('deveRespeitarAEscolhaAoRefazerAPrevia', async () => {
    comAvisos({ [GRAVAR]: semRede })
    await irAtePrevia()
    await userEvent.click(caixa(3))
    await clicar('Importar 3 transações')
    await clicar('Refazer a prévia')
    await waitFor(() => expect(screen.queryByRole('alert')).not.toBeInTheDocument())
    expect(caixa(3)).toBeChecked()
    expect(caixa(5)).not.toBeChecked()
  })
})

describe('totais da prévia', () => {
  it('deveSomarOArquivoInteiroEAtualizarAoMarcar', async () => {
    const linhas = Array.from({ length: 60 }, (_, i) => linha(i + 2, { valorCentavos: i % 2 ? 10 : -20 }))
    abrir({ [PREVER]: () => [200, previa([...linhas, duplicada(90), comErro(91)])] })
    await irAtePrevia()
    expect(totais()).toEqual(['+R$ 3,00', '−R$ 6,00'])
    await userEvent.click(caixa(2))
    expect(totais()).toEqual(['+R$ 3,00', '−R$ 5,80'])
    await clicar('Desmarcar todas')
    expect(totais()).toEqual(['R$ 0,00', 'R$ 0,00'])
  })

  it('naoDeveMostrarTotaisSemLinhasNovas', async () => {
    abrir({ [PREVER]: () => [200, previa([duplicada(2)])] })
    await irAtePrevia()
    expect(screen.queryByText('Entradas')).not.toBeInTheDocument()
  })
})

describe('sinal dos valores', () => {
  const POSITIVA = { ...ANALISE, amostra: [['01/12/2026', 'LOJA', '12,50'], ['02/12/2026', 'BAR', '9,00'], ['03/12/2026', 'PAGTO', '-21,50']] }

  it('deveOferecerAInversaoNoCartaoSemLigarSozinho', async () => {
    const api = abrir({ 'GET /api/contas': () => [200, [FATURA]], [ANALISAR]: () => [200, POSITIVA] })
    await irAteColunas()
    expect(screen.getByText(/Esta conta é um cartão/)).toBeInTheDocument()
    expect(inverter()).not.toBeChecked()
    await clicar('Inverter o sinal')
    expect(inverter()).toBeChecked()
    expect(inverter()).toHaveFocus()
    expect(screen.queryByText(/Esta conta é um cartão/)).not.toBeInTheDocument()
    await clicar('Ver a prévia')
    await titulo('Confira antes de importar')
    expect(api.enviados(PREVER)[0]?.partes?.dados).toMatchObject({ layout: { inverterSinal: true } })
  })

  it.each([
    { caso: 'a conta não é cartão', conta: BANCO, analise: POSITIVA },
    { caso: 'os valores são negativos', conta: FATURA, analise: ANALISE },
    { caso: 'já está invertido', conta: FATURA, analise: { ...POSITIVA, sugestao: { ...LAYOUT, inverterSinal: true } } },
    { caso: 'falta a coluna do valor', conta: FATURA, analise: { ...POSITIVA, sugestao: { ...LAYOUT, colunaValor: null } } },
    {
      caso: 'há débito e crédito',
      conta: FATURA,
      analise: { ...POSITIVA, sugestao: { ...LAYOUT, colunaValor: null, colunaDebito: 2, colunaCredito: 1 } },
    },
  ])('naoDeveAvisarQuando $caso', async ({ conta, analise }) => {
    abrir({ 'GET /api/contas': () => [200, [conta]], [ANALISAR]: () => [200, analise] })
    await irAteColunas()
    expect(screen.queryByText(/Esta conta é um cartão/)).not.toBeInTheDocument()
  })

  it('deveDestacarQueOPerfilInverteOSinal', async () => {
    abrir({
      [ANALISAR]: () => [200, { ...ANALISE, perfilId: 7 }],
      [`GET ${PERFIS}`]: () => [200, [PERFIL]],
      [`GET ${PERFIS}/7`]: () => [200, PERFIL],
    })
    await irAteColunas()
    expect(screen.getByText(/o sinal está invertido/)).toBeInTheDocument()
    await userEvent.selectOptions(await screen.findByLabelText('Perfil salvo'), 'Nenhum, usar a sugestão')
    expect(screen.queryByText(/o sinal está invertido/)).not.toBeInTheDocument()
  })
})

describe('limites da API na prévia', () => {
  it.each([
    { status: 409, detalhe: 'Você já tem uma importação em andamento.' },
    { status: 503, detalhe: 'O servidor está ocupado com outros arquivos.' },
  ])('deveMostrarAMensagemDo $status e manter as escolhas', async ({ status, detalhe }) => {
    const api = abrir({ [PREVER]: () => [status, { detail: detalhe }] })
    await irAteColunas()
    await userEvent.click(inverter())
    await clicar('Ver a prévia')
    expect(await screen.findByRole('alert')).toHaveTextContent(detalhe)
    expect(inverter()).toBeChecked()
    api.rotas[PREVER] = () => [200, PREVIA]
    await clicar('Ver a prévia')
    expect(await titulo('Confira antes de importar')).toBeInTheDocument()
  })

  it.each([409, 503])('deveManterAsMarcacoesQuandoRefazerRecebe %i', async (status) => {
    const api = abrir({ [GRAVAR]: semRede })
    await irAtePrevia()
    await userEvent.click(caixa(2))
    await clicar('Importar 1 transação')
    await screen.findByText(/não confirmou a importação/)
    api.rotas[PREVER] = () => [status, { detail: 'Aguarde a outra importação.' }]
    await clicar('Refazer a prévia')
    expect(await screen.findByText('Aguarde a outra importação.')).toBeInTheDocument()
    expect(caixa(2)).not.toBeChecked()
    expect(caixa(3)).toBeChecked()
  })
})

it('naoDeveEscolherOutraContaAoTrocarOArquivoDepoisQueAEscolhidaSumiu', async () => {
  let contas = [BANCO, { ...FATURA, id: 6 }]
  const api = abrir({ 'GET /api/contas': () => [200, contas], [PREVER]: () => [404, { detail: 'Conta não encontrada.' }] })
  await userEvent.selectOptions(await screen.findByLabelText('Conta deste extrato'), 'Banco')
  await irAteColunas()
  contas = [{ ...FATURA, id: 6 }]
  await clicar('Ver a prévia')
  await titulo('Escolha a conta e o arquivo')
  await waitFor(() => expect(screen.queryByRole('option', { name: 'Banco' })).not.toBeInTheDocument())
  await userEvent.upload(screen.getByLabelText(/Arquivo do extrato/), new File(['a;b'], 'outro.csv'))
  await waitFor(() => expect(api.enviados(ANALISAR)).toHaveLength(2))
  await screen.findByRole('button', { name: 'Continuar' })
  const conta = screen.getByLabelText('Conta deste extrato')
  expect(conta).toHaveValue('')
  expect(conta).toHaveAccessibleDescription(/não existe mais/)
  await userEvent.selectOptions(conta, 'Fatura')
  expect(conta).toBeValid()
  await clicar('Continuar')
  expect(await titulo('Diga o que é cada coluna')).toBeInTheDocument()
})
