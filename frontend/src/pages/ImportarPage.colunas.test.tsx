import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it } from 'vitest'
import { iniciarSessao } from '../api/sessao'
import { ANA, type Resposta } from '../test/api'
import {
  abrir,
  analisado,
  ANALISE,
  clicar,
  fixado,
  irAteColunas,
  irAtePrevia,
  LAYOUT,
  PERFIL,
  recusa,
  titulo,
} from '../test/importacao'

const ANALISAR = 'POST /api/importacoes/analise'
const PREVER = 'POST /api/importacoes/previa'
const PERFIS = '/api/importacoes/perfis'
const PAR = { ...LAYOUT, colunaValor: null, colunaDebito: 2, colunaCredito: 3 }
const ANALISE_DO_PAR = {
  ...ANALISE,
  colunas: ['Data', 'Histórico', 'Débito', 'Crédito'],
  amostra: [['01/12/2026', 'PADARIA', '12,50', '']],
  sugestao: PAR,
}
const maisOpcoes = () => screen.getByText('Mais opções').closest('details')
const inverter = () => screen.getByRole('checkbox', { name: /Inverter o sinal/ })

beforeEach(() => {
  iniciarSessao(ANA)
  window.location.hash = '#/importar'
})

describe('erro da API em cada campo do layout', () => {
  it.each([
    { campo: 'colunaData', rotulo: 'Data', analise: ANALISE, escondido: false },
    { campo: 'colunaDescricao', rotulo: 'Descrição', analise: ANALISE, escondido: false },
    { campo: 'colunaValor', rotulo: 'Valor', analise: ANALISE, escondido: false },
    { campo: 'inverterSinal', rotulo: /Inverter o sinal/, analise: ANALISE, escondido: false },
    { campo: 'colunaDebito', rotulo: 'Débito', analise: ANALISE_DO_PAR, escondido: false },
    { campo: 'colunaCredito', rotulo: 'Crédito', analise: ANALISE_DO_PAR, escondido: false },
    { campo: 'separador', rotulo: 'O que separa as colunas', analise: ANALISE, escondido: true },
    { campo: 'decimal', rotulo: 'Como os centavos aparecem', analise: ANALISE, escondido: true },
    { campo: 'temCabecalho', rotulo: /A primeira linha tem os nomes/, analise: ANALISE, escondido: true },
  ])('deveMostrarEFocar layout.$campo', async ({ campo, rotulo, analise, escondido }) => {
    abrir({ [ANALISAR]: () => [200, analise], [PREVER]: () => recusa(`layout.${campo}`, `Recusado: ${campo}.`) })
    await irAteColunas()
    expect(maisOpcoes()).not.toHaveAttribute('open')
    await clicar('Ver a prévia')
    await waitFor(() => expect(screen.getByLabelText(rotulo)).toHaveAccessibleDescription(new RegExp(`Recusado: ${campo}\\.`)))
    expect(screen.getByLabelText(rotulo)).toBeInvalid()
    expect(screen.getByLabelText(rotulo)).toHaveFocus()
    if (escondido) expect(maisOpcoes()).toHaveAttribute('open')
    else expect(maisOpcoes()).not.toHaveAttribute('open')
  })

  it('deveVirarMensagemGeralQuandoOCampoNaoEstaNaTela', async () => {
    abrir({ [PREVER]: () => recusa('layout.colunaDebito', 'Débito e valor não podem vir juntos.') })
    await irAteColunas()
    await clicar('Ver a prévia')
    expect(await screen.findByRole('alert')).toHaveTextContent('Débito e valor não podem vir juntos.')
  })

  it('deveVoltarDaGravacaoAoCampoELimparQuandoAPessoaCorrige', async () => {
    abrir({ 'POST /api/importacoes': () => recusa('layout.decimal', 'Decimal errado.') })
    await irAtePrevia()
    await clicar('Importar 2 transações')
    await titulo('Diga o que é cada coluna')
    const decimal = screen.getByLabelText('Como os centavos aparecem')
    expect(decimal).toHaveFocus()
    await userEvent.selectOptions(decimal, 'PONTO')
    expect(decimal).toBeValid()
    expect(screen.queryByText('Decimal errado.')).not.toBeInTheDocument()
  })
})

describe('colunas', () => {
  it('deveEnviarDebitoECreditoSemColunaDeValor', async () => {
    const api = abrir({ [ANALISAR]: () => [200, { ...ANALISE_DO_PAR, sugestao: { ...LAYOUT, inverterSinal: true } }] })
    await irAteColunas()
    await userEvent.click(screen.getByRole('radio', { name: 'Débito e crédito' }))
    await userEvent.selectOptions(screen.getByLabelText('Débito'), 'Débito')
    await clicar('Ver a prévia')
    expect(screen.getByLabelText('Crédito')).toHaveAccessibleDescription('Escolha a coluna do crédito.')
    expect(screen.getByLabelText('Crédito')).toHaveFocus()
    expect(api.enviados(PREVER)).toHaveLength(0)

    await userEvent.selectOptions(screen.getByLabelText('Crédito'), 'Crédito')
    await clicar('Ver a prévia')
    await titulo('Confira antes de importar')
    expect(api.enviados(PREVER)[0]?.partes?.dados).toEqual({ contaId: 5, layout: PAR })
  })

  it('deveRecusarColunaRepetidaSemEnviar', async () => {
    const api = abrir()
    await irAteColunas()
    await userEvent.selectOptions(screen.getByLabelText('Valor'), 'Data')
    await clicar('Ver a prévia')
    expect(screen.getByLabelText('Valor')).toHaveAccessibleDescription('Esta coluna já está em Data. Escolha outra.')
    expect(screen.getByLabelText('Valor')).toHaveFocus()
    expect(api.enviados(PREVER)).toHaveLength(0)
  })

  it('deveEnviarOCabecalhoDesligado', async () => {
    const api = abrir()
    await irAteColunas()
    await userEvent.click(screen.getByLabelText(/A primeira linha tem os nomes/))
    await waitFor(() => expect(screen.queryByText('Relendo o arquivo…', { selector: 'p' })).not.toBeInTheDocument())
    expect(api.enviados(ANALISAR)[1]?.partes?.dados).toEqual({ separador: 'PONTO_E_VIRGULA', temCabecalho: false })
    await clicar('Ver a prévia')
    await titulo('Confira antes de importar')
    expect(api.enviados(PREVER)[0]?.partes?.dados).toEqual({ contaId: 5, layout: { ...LAYOUT, temCabecalho: false } })
  })

  it('deveRecuperarAsColunasAoVoltarParaOSeparadorSugerido', async () => {
    const semColunas = { ...LAYOUT, separador: 'VIRGULA', colunaData: null, colunaDescricao: null, colunaValor: null }
    const api = abrir({
      [ANALISAR]: (pedido) => [
        200,
        fixado(pedido)?.separador === 'VIRGULA' ? { ...ANALISE, sugestao: semColunas } : analisado(pedido),
      ],
    })
    await irAteColunas()
    const separador = screen.getByLabelText('O que separa as colunas')
    await userEvent.selectOptions(separador, 'VIRGULA')
    await waitFor(() => expect(screen.getByLabelText('Descrição')).toHaveValue(''))
    await userEvent.selectOptions(separador, 'PONTO_E_VIRGULA')
    await waitFor(() => expect(screen.getByLabelText('Descrição')).toHaveDisplayValue('Histórico'))
    await clicar('Ver a prévia')
    await titulo('Confira antes de importar')
    expect(api.enviados(PREVER)[0]?.partes?.dados).toEqual({ contaId: 5, layout: LAYOUT })
  })
})

describe('perfis', () => {
  const comPerfis = (rotas = {}) => abrir({ [`GET ${PERFIS}`]: () => [200, [PERFIL]], ...rotas })

  it('deveAplicarOPerfilEVoltarASugestao', async () => {
    const api = comPerfis()
    await irAteColunas()
    const perfil = await screen.findByLabelText('Perfil salvo')
    expect(inverter()).not.toBeChecked()
    await userEvent.selectOptions(perfil, 'Banco X')
    expect(screen.getByText('Perfil “Banco X” aplicado.')).toBeInTheDocument()
    expect(inverter()).toBeChecked()
    await userEvent.selectOptions(perfil, 'Nenhum, usar a sugestão')
    expect(screen.getByText('Voltamos à sugestão para este arquivo.')).toBeInTheDocument()
    expect(inverter()).not.toBeChecked()

    await userEvent.selectOptions(perfil, 'Banco X')
    await clicar('Ver a prévia')
    await titulo('Confira antes de importar')
    expect(api.enviados(PREVER)[0]?.partes?.dados).toEqual({ contaId: 5, layout: PERFIL.layout })
  })

  it('deveAtualizarOPerfilComAsColunasDeAgora', async () => {
    const api = comPerfis({ [`PUT ${PERFIS}/7`]: () => [200, { ...PERFIL, layout: LAYOUT }] as Resposta })
    await irAteColunas()
    await userEvent.selectOptions(await screen.findByLabelText('Perfil salvo'), 'Banco X')
    await userEvent.click(inverter())
    await clicar('Atualizar perfil')
    expect(screen.getByLabelText('Nome do perfil')).toHaveValue('Banco X')
    await clicar('Atualizar')
    expect(await screen.findByText('Perfil “Banco X” salvo.')).toBeInTheDocument()
    expect(api.enviados(`PUT ${PERFIS}/7`)[0]?.corpo).toEqual({
      nome: 'Banco X',
      layout: LAYOUT,
      cabecalho: ['Data', 'Histórico', 'Valor'],
    })
    expect(api.enviados(`GET ${PERFIS}`)).toHaveLength(2)
  })

  it('deveApagarOPerfilSemPerderAsColunas', async () => {
    let lista = [PERFIL]
    const api = comPerfis({
      [`GET ${PERFIS}`]: () => [200, lista] as Resposta,
      [`DELETE ${PERFIS}/7`]: () => {
        lista = []
        return [204] as Resposta
      },
    })
    await irAteColunas()
    await userEvent.selectOptions(await screen.findByLabelText('Perfil salvo'), 'Banco X')
    await clicar('Apagar perfil')
    const dialogo = screen.getByRole('dialog', { name: 'Apagar perfil' })
    expect(dialogo).toHaveTextContent('Apagar o perfil Banco X?')
    await userEvent.click(within(dialogo).getByRole('button', { name: 'Apagar' }))
    expect(await screen.findByText(/Perfil apagado\. As colunas escolhidas continuam aqui/)).toBeInTheDocument()
    expect(inverter()).toBeChecked()
    expect(screen.queryByLabelText('Perfil salvo')).not.toBeInTheDocument()
    expect(api.enviados(`DELETE ${PERFIS}/7`)).toHaveLength(1)
  })

  it('deveManterODialogoAbertoQuandoONomeJaExiste', async () => {
    const api = abrir({ [`POST ${PERFIS}`]: () => [409, { detail: 'Você já tem um perfil com este nome.' }] })
    await irAteColunas()
    await clicar(/Salvar estas escolhas/)
    const dialogo = screen.getByRole('dialog', { name: 'Salvar perfil' })
    await userEvent.type(within(dialogo).getByLabelText('Nome do perfil'), 'banco x{Enter}')
    expect(await within(dialogo).findByRole('alert')).toHaveTextContent('Você já tem um perfil com este nome.')
    expect(within(dialogo).getByLabelText('Nome do perfil')).toHaveValue('banco x')

    api.rotas[`POST ${PERFIS}`] = () => recusa('nome', 'Este nome já existe.', 409)
    await userEvent.click(within(dialogo).getByRole('button', { name: 'Salvar' }))
    await waitFor(() =>
      expect(within(dialogo).getByLabelText('Nome do perfil')).toHaveAccessibleDescription(/Este nome já existe\./),
    )
    expect(within(dialogo).getByLabelText('Nome do perfil')).toHaveFocus()
  })

  it('devePedirONomeSemEnviar', async () => {
    const api = abrir()
    await irAteColunas()
    await clicar(/Salvar estas escolhas/)
    await userEvent.type(screen.getByLabelText('Nome do perfil'), '  {Enter}')
    expect(screen.getByLabelText('Nome do perfil')).toHaveAccessibleDescription(/Informe um nome para o perfil\./)
    expect(api.enviados(`POST ${PERFIS}`)).toHaveLength(0)
  })

  it('deveLevarOErroDeColunaDoPerfilAoCampoForaDoDialogo', async () => {
    abrir({ [`POST ${PERFIS}`]: () => recusa('layout.colunaValor', 'Coluna inválida.') })
    await irAteColunas()
    await clicar(/Salvar estas escolhas/)
    await userEvent.type(screen.getByLabelText('Nome do perfil'), 'Novo{Enter}')
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
    expect(screen.getByLabelText('Valor')).toHaveAccessibleDescription('Coluna inválida.')
    expect(screen.getByLabelText('Valor')).toHaveFocus()
  })

  it('deveImportarMesmoSemAListaDePerfis', async () => {
    const api = abrir({ [`GET ${PERFIS}`]: () => [400, { detail: 'Falhou.' }] })
    await irAteColunas()
    expect(await screen.findByRole('alert')).toHaveTextContent('Não deu para carregar seus perfis salvos. Falhou.')
    api.rotas[`GET ${PERFIS}`] = () => [200, [PERFIL]]
    await clicar('Tentar de novo')
    expect(await screen.findByLabelText('Perfil salvo')).toBeInTheDocument()
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
    await clicar('Ver a prévia')
    expect(await titulo('Confira antes de importar')).toBeInTheDocument()
  })

  it('devePedirAColunaQueOPerfilTemEOArquivoNao', async () => {
    const api = comPerfis({
      [`GET ${PERFIS}`]: () => [200, [{ ...PERFIL, layout: { ...LAYOUT, colunaValor: 9 } }]] as Resposta,
    })
    await irAteColunas()
    await userEvent.selectOptions(await screen.findByLabelText('Perfil salvo'), 'Banco X')
    expect(screen.getByLabelText('Valor')).toHaveValue('')
    await clicar('Ver a prévia')
    expect(screen.getByLabelText('Valor')).toHaveAccessibleDescription('Escolha a coluna do valor.')
    expect(api.enviados(PREVER)).toHaveLength(0)
  })

  it.each([404, 500])('deveSeguirComASugestaoQuandoOPerfilSugeridoFalhaCom%i', async (status) => {
    comPerfis({
      [ANALISAR]: () => [200, { ...ANALISE, perfilId: 7 }] as Resposta,
      [`GET ${PERFIS}/7`]: () => [status, { detail: 'Falhou.' }] as Resposta,
    })
    await irAteColunas()
    expect(inverter()).not.toBeChecked()
    expect(await screen.findByLabelText('Perfil salvo')).toHaveDisplayValue('Nenhum, usar a sugestão')
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
    expect(screen.queryByText(/Usamos o perfil/)).not.toBeInTheDocument()
    expect(screen.getByText(/não deu para abri-lo\. Seguimos com a sugestão/)).toBeInTheDocument()
  })

  it('deveManterAPreviaEAsMarcacoesDepoisDeSalvarOPerfil', async () => {
    const api = abrir({ [`POST ${PERFIS}`]: () => [201, { ...PERFIL, id: 8, nome: 'Novo', layout: LAYOUT }] })
    await irAtePrevia()
    await userEvent.click(screen.getByRole('checkbox', { name: /linha 2,/ }))
    await clicar('Voltar')
    await clicar(/Salvar estas escolhas/)
    await userEvent.type(screen.getByLabelText('Nome do perfil'), 'Novo{Enter}')
    await screen.findByText('Perfil “Novo” salvo.')
    await clicar('Ver a prévia')
    expect(await screen.findByRole('checkbox', { name: /linha 2,/ })).not.toBeChecked()
    expect(api.enviados(PREVER)).toHaveLength(1)
  })
})
