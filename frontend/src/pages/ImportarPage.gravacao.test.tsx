import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it } from 'vitest'
import { iniciarSessao } from '../api/sessao'
import { ANA, BANCO, respostaPresa, type Resposta } from '../test/api'
import {
  abrir,
  campoDoArquivo,
  CARTAO,
  clicar,
  comErro,
  duplicada,
  irAteColunas,
  irAtePrevia,
  LAYOUT,
  linha,
  previa,
  PREVIA,
  recusa,
  semRede,
  titulo,
} from '../test/importacao'

const PREVER = 'POST /api/importacoes/previa'
const GRAVAR = 'POST /api/importacoes'
const conta = () => screen.findByLabelText('Conta deste extrato')
const desmarcar = (numero: number) =>
  userEvent.click(screen.getByRole('checkbox', { name: new RegExp(`linha ${numero},`) }))
const anunciado = (texto: string) => screen.getAllByRole('status').some((regiao) => regiao.textContent === texto)

beforeEach(() => {
  iniciarSessao(ANA)
  window.location.hash = '#/importar'
})

describe('gravação sem resposta', () => {
  it.each<{ caso: string; falha: () => Resposta | Promise<Resposta> }>([
    { caso: 'falta de rede', falha: semRede },
    { caso: '502', falha: () => [502] },
    { caso: '503 da hospedagem', falha: () => [503] },
    { caso: '504', falha: () => [504] },
    { caso: 'resposta ilegível', falha: () => [201] },
  ])('deveExigirAPreviaRefeitaDepoisDe $caso', async ({ falha }) => {
    const api = abrir({ [GRAVAR]: falha })
    await irAtePrevia()
    await clicar('Importar 2 transações')
    expect(await screen.findByRole('alert')).toHaveTextContent(/pode ter sido gravada/)
    expect(screen.queryByRole('button', { name: /^Importar \d/ })).not.toBeInTheDocument()
    screen.getAllByRole('checkbox').forEach((caixa) => expect(caixa).toBeDisabled())
    expect(api.enviados(GRAVAR)).toHaveLength(1)
  })

  it('deveManterAsMarcacoesEEnviarEmIgnorarAsDesmarcadasEAsDuplicadas', async () => {
    const api = abrir({
      [PREVER]: () => [200, previa([linha(2), linha(3), linha(4), comErro(5)])],
      [GRAVAR]: semRede,
    })
    await irAtePrevia()
    await desmarcar(2)
    await desmarcar(3)
    await clicar('Importar 1 transação')
    await screen.findByRole('alert')

    api.rotas[PREVER] = () => [200, previa([duplicada(2), linha(3), linha(4), comErro(5)])]
    api.rotas[GRAVAR] = () => [201, { gravadas: 1, duplicadas: 1, erros: 1, ignoradas: 1 }]
    await clicar('Refazer a prévia')
    await waitFor(() => expect(screen.queryByRole('alert')).not.toBeInTheDocument())
    expect(await titulo('Confira antes de importar')).toHaveFocus()
    expect(screen.getByRole('checkbox', { name: /linha 3,/ })).not.toBeChecked()
    expect(screen.getByRole('checkbox', { name: /linha 4,/ })).toBeChecked()
    await clicar('Importar 1 transação')
    await titulo('1 transação importada')
    expect(api.enviados(GRAVAR)[1]?.partes?.dados).toMatchObject({ ignorar: [2, 3] })
  })

  it('deveContinuarIncertaQuandoRefazerFalhaOuAPessoaVolta', async () => {
    const api = abrir({ [GRAVAR]: semRede })
    await irAtePrevia()
    await clicar('Importar 2 transações')
    await screen.findByText(/não confirmou a importação/)
    api.rotas[PREVER] = () => [500]
    await clicar('Refazer a prévia')
    expect(await screen.findByText(/O servidor está com problemas/)).toBeInTheDocument()
    expect(screen.getByText(/não confirmou a importação/)).toBeInTheDocument()

    api.rotas[PREVER] = () => [200, PREVIA]
    await clicar('Voltar')
    await clicar('Ver a prévia')
    await titulo('Confira antes de importar')
    expect(api.enviados(PREVER)).toHaveLength(3)
    expect(screen.queryByText(/não confirmou a importação/)).not.toBeInTheDocument()
  })
})

describe('erro da API na gravação', () => {
  it.each([
    { status: 409, detalhe: 'Outra importação está em andamento.' },
    { status: 500, detalhe: 'Erro interno.' },
    { status: 503, detalhe: 'A operação foi cancelada, sem alterar nada.' },
  ])('deveMostrarOErroSemPerderAsMarcacoes no $status', async ({ status, detalhe }) => {
    const api = abrir({ [GRAVAR]: () => [status, { detail: detalhe }] })
    await irAtePrevia()
    await desmarcar(2)
    await clicar('Importar 1 transação')
    expect(await screen.findByRole('alert')).toHaveTextContent(detalhe)
    expect(screen.getByRole('checkbox', { name: /linha 2,/ })).not.toBeChecked()

    api.rotas[GRAVAR] = () => [201, { gravadas: 1, duplicadas: 1, erros: 1, ignoradas: 1 }]
    await clicar('Importar 1 transação')
    expect(await titulo('1 transação importada')).toHaveFocus()
    expect(api.enviados(GRAVAR).map(({ partes }) => partes?.dados)).toEqual([
      expect.objectContaining({ ignorar: [2, 4] }),
      expect.objectContaining({ ignorar: [2, 4] }),
    ])
  })

  it.each<{ caso: string; resposta: Resposta; mensagem: RegExp }>([
    { caso: 'o 413', resposta: [413, { detail: 'Grande.' }], mensagem: /grande demais\. O máximo é 1 MB/ },
    { caso: 'o arquivo recusado', resposta: recusa('arquivo', 'O arquivo não tem linhas de dados.'), mensagem: /não tem linhas/ },
  ])('devePedirOutroArquivoDepoisDe $caso', async ({ resposta, mensagem }) => {
    abrir({ [GRAVAR]: () => resposta })
    await irAtePrevia()
    await clicar('Importar 2 transações')
    await titulo('Escolha a conta e o arquivo')
    expect(await campoDoArquivo()).toHaveAccessibleDescription(mensagem)
    expect(await campoDoArquivo()).toHaveFocus()
    expect(screen.queryByText('extrato.csv')).not.toBeInTheDocument()
    expect(await conta()).toHaveDisplayValue('Banco')
  })

  it.each([
    { passo: 'na prévia', rota: PREVER, ir: irAteColunas, botao: 'Ver a prévia' },
    { passo: 'na gravação', rota: GRAVAR, ir: irAtePrevia, botao: 'Importar 2 transações' },
  ])('devePedirOutraContaDepoisDo404 $passo', async ({ rota, ir, botao }) => {
    let contas = [BANCO, CARTAO]
    const api = abrir({
      'GET /api/contas': () => [200, contas],
      [rota]: () => [404, { detail: 'Conta não encontrada.' }],
    })
    await userEvent.selectOptions(await conta(), 'Banco')
    await ir()
    contas = [CARTAO]
    await clicar(botao)
    await titulo('Escolha a conta e o arquivo')
    expect(await conta()).toHaveAccessibleDescription(/não existe mais\. Escolha outra/)
    expect(await conta()).toHaveFocus()
    await waitFor(() => expect(screen.queryByRole('option', { name: 'Banco' })).not.toBeInTheDocument())
    // A única conta que sobrou não é escolhida sozinha.
    expect(await conta()).toHaveValue('')

    api.rotas[rota] = () => [200, PREVIA]
    await userEvent.selectOptions(await conta(), 'Cartão')
    await clicar('Continuar')
    await clicar('Ver a prévia')
    await titulo('Confira antes de importar')
    expect(api.enviados(PREVER).at(-1)?.partes?.dados).toMatchObject({ contaId: 6 })
  })

  it.each([
    { passo: 'na prévia', rota: PREVER, ir: irAteColunas, botao: 'Ver a prévia' },
    { passo: 'na gravação', rota: GRAVAR, ir: irAtePrevia, botao: 'Importar 2 transações' },
  ])('devePedirOutraContaMesmoSeAListaNaoAtualizar $passo', async ({ rota, ir, botao }) => {
    const api = abrir({ [rota]: () => [404, { detail: 'Conta não encontrada.' }] })
    await ir()
    api.rotas['GET /api/contas'] = () => [400, { detail: 'Falhou.' }]
    await clicar(botao)
    await titulo('Escolha a conta e o arquivo')
    expect(await conta()).toHaveAccessibleDescription(/não existe mais\. Escolha outra/)
    expect(await conta()).toHaveValue('')
  })

  it('deveMostrarOErroDaContaNoCampoDela', async () => {
    abrir({ [PREVER]: () => recusa('contaId', 'Informe a conta.') })
    await irAteColunas()
    await clicar('Ver a prévia')
    await titulo('Escolha a conta e o arquivo')
    expect(await conta()).toHaveAccessibleDescription(/Informe a conta\./)
    expect(screen.getByText('extrato.csv')).toBeInTheDocument()
  })

  it.each([
    { passo: 'análise', rota: 'POST /api/importacoes/analise', cliques: 0 },
    { passo: 'prévia', rota: PREVER, cliques: 1 },
    { passo: 'gravação', rota: GRAVAR, cliques: 2 },
  ])('devePedirLoginDeNovoCom401Na $passo', async ({ rota, cliques }) => {
    const api = abrir({ [rota]: () => [401, { detail: 'Token vencido.' }] })
    if (cliques === 0) await userEvent.upload(await campoDoArquivo(), new File(['a;b'], 'extrato.csv'))
    if (cliques === 1) await irAteColunas()
    if (cliques === 2) await irAtePrevia()
    if (cliques > 0) await clicar(cliques === 1 ? 'Ver a prévia' : 'Importar 2 transações')
    expect(await screen.findByLabelText('E-mail')).toBeInTheDocument()
    expect(screen.getByText(/sessão/i)).toBeInTheDocument()
    expect(api.enviados(rota)).toHaveLength(1)
  })
})

describe('resultado', () => {
  it.each([
    { numeros: { gravadas: 1, duplicadas: 2, erros: 1, ignoradas: 0 }, texto: /mas 1 foi gravada\..*por outra aba/ },
    { numeros: { gravadas: 1, duplicadas: 1, erros: 1, ignoradas: 0 }, texto: /mas 1 foi gravada\. Algo mudou/ },
    { numeros: { gravadas: 3, duplicadas: 0, erros: 1, ignoradas: 0 }, texto: /mas 3 foram gravadas\..*passaram a valer/ },
  ])('deveExplicarQuandoGravou $numeros.gravadas com $numeros.duplicadas duplicadas', async ({ numeros, texto }) => {
    abrir({ [GRAVAR]: () => [201, numeros] })
    await irAtePrevia()
    await clicar('Importar 2 transações')
    expect(await screen.findByText(/Você ia gravar 2 transações/)).toHaveTextContent(texto)
  })

  it('deveContarOQueFicouDeFora', async () => {
    abrir({ [GRAVAR]: () => [201, { gravadas: 0, duplicadas: 1200, erros: 3, ignoradas: 7 }] })
    await irAtePrevia()
    await clicar('Importar 2 transações')
    expect(await titulo('Nenhuma transação importada')).toHaveFocus()
    expect(screen.getAllByRole('listitem').map((li) => li.textContent)).toEqual(
      expect.arrayContaining([
        'Duplicadas, que já estavam no CashFlow1.200',
        'Com erro, que não deu para ler3',
        'Desmarcadas por você7',
      ]),
    )
  })
})

it('deveAnunciarCadaEspera', async () => {
  const [analise, conferencia, gravacao] = [respostaPresa(), respostaPresa(), respostaPresa()]
  abrir({
    'POST /api/importacoes/analise': () => analise.espera,
    [PREVER]: () => conferencia.espera,
    [GRAVAR]: () => gravacao.espera,
  })
  await userEvent.upload(await campoDoArquivo(), new File(['a;b'], 'extrato.csv'))
  await waitFor(() => expect(anunciado('Lendo o arquivo…')).toBe(true))
  analise.liberar(200, { colunas: ['Data', 'Texto', 'Valor'], amostra: [], sugestao: LAYOUT, perfilId: null, avisos: [] })
  await clicar('Ver a prévia')
  await waitFor(() => expect(anunciado('Conferindo as linhas…')).toBe(true))
  conferencia.liberar(200, PREVIA)
  await clicar('Importar 2 transações')
  await waitFor(() => expect(anunciado('Importando…')).toBe(true))
  screen.getAllByRole('checkbox').forEach((caixa) => expect(caixa).toBeDisabled())
  expect(screen.getByRole('button', { name: 'Voltar' })).toBeDisabled()
  gravacao.liberar(201, { gravadas: 2, duplicadas: 1, erros: 1, ignoradas: 0 })
  expect(await titulo('2 transações importadas')).toHaveFocus()
})

it.each<{ caso: string; falha: () => Resposta | Promise<Resposta> }>([
  { caso: 'gravar', falha: () => [201, { gravadas: 2, duplicadas: 1, erros: 1, ignoradas: 0 }] },
  { caso: 'ficar sem resposta', falha: semRede },
])('deveBuscarAsTransacoesDeNovoDepoisDe $caso', async ({ falha }) => {
  window.location.hash = '#/'
  const api = abrir({ [GRAVAR]: falha })
  await screen.findByText('Padaria')
  await userEvent.click(screen.getByRole('link', { name: 'Importar' }))
  await irAtePrevia()
  await clicar('Importar 2 transações')
  await screen.findByText(/transações importadas|não confirmou a importação/)
  const antes = api.enviados('GET /api/transacoes').length
  await userEvent.click(screen.getByRole('link', { name: 'Transações' }))
  await waitFor(() => expect(api.enviados('GET /api/transacoes')).toHaveLength(antes + 1))
})
