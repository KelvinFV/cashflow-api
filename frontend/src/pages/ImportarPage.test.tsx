import { fireEvent, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, expect, it } from 'vitest'
import { iniciarSessao, sair } from '../api/sessao'
import type { AnaliseCsv } from '../api/tipos'
import { ANA, BANCO, BIA, pagina, respostaPresa } from '../test/api'
import {
  abrir,
  ANALISE,
  clicar,
  escolher,
  extrato,
  fixado,
  irAtePrevia,
  LAYOUT,
  linha,
  PERFIL,
  previa,
  titulo,
} from '../test/importacao'

beforeEach(() => {
  iniciarSessao(ANA)
  window.location.hash = '#/importar'
})

it('importa do arquivo ao resultado, sem as linhas desmarcadas', async () => {
  const api = abrir()
  await escolher()
  expect(await titulo('Diga o que é cada coluna')).toHaveFocus()
  expect(screen.getByLabelText('Descrição')).toHaveDisplayValue('Histórico')
  await clicar('Ver a prévia')

  expect(await titulo('Confira antes de importar')).toHaveFocus()
  expect(screen.getByRole('row', { name: /COMPRA 5/ })).toHaveTextContent('Data inválida.')
  await userEvent.click(screen.getByRole('checkbox', { name: /linha 3/ }))
  await clicar('Importar 1 transação')

  expect(await titulo('1 transação importada')).toHaveFocus()
  const [analise] = api.enviados('POST /api/importacoes/analise')
  expect(analise?.tipo).toBeNull()
  expect(analise?.partes?.arquivo.name).toBe('extrato.csv')
  expect(api.enviados('POST /api/importacoes/previa')[0]?.partes?.dados).toEqual({ contaId: 5, layout: LAYOUT })
  const [gravacao] = api.enviados('POST /api/importacoes')
  expect(gravacao?.partes?.dados).toEqual({ contaId: 5, layout: LAYOUT, ignorar: [3, 4] })
  expect(await gravacao?.partes?.arquivo.text()).toBe(await extrato().text())
  expect(screen.queryByText(/Você ia gravar/)).not.toBeInTheDocument()

  await clicar('Importar outro arquivo')
  expect(await titulo('Escolha a conta e o arquivo')).toHaveFocus()
  expect(screen.queryByText('extrato.csv')).not.toBeInTheDocument()
})

it('recusa arquivo vazio ou grande demais sem enviar', async () => {
  const api = abrir()
  await escolher(extrato('vazio.csv', ''))
  expect(screen.getByLabelText(/Arquivo do extrato/)).toHaveAccessibleDescription(/está vazio/)
  await escolher(extrato('grande.csv', 'a'.repeat(1024 * 1024 + 1)))
  expect(screen.getByLabelText(/Arquivo do extrato/)).toHaveAccessibleDescription(/mais de 1 MB/)
  expect(api.enviados('POST /api/importacoes/analise')).toHaveLength(0)
})

it('aceita o arquivo arrastado e pede a conta antes de seguir', async () => {
  abrir({ 'GET /api/contas': () => [200, [BANCO, { ...BANCO, id: 6, nome: 'Cartão' }]] })
  const campo = await screen.findByLabelText(/Arquivo do extrato/)
  fireEvent.drop(campo, { dataTransfer: { files: [extrato()] } })
  await waitFor(() => expect(screen.getByRole('button', { name: 'Continuar' })).toBeInTheDocument())
  await clicar('Continuar')
  expect(screen.getByLabelText('Conta deste extrato')).toHaveFocus()
  await userEvent.selectOptions(screen.getByLabelText('Conta deste extrato'), 'Cartão')
  await clicar('Continuar')
  expect(await titulo('Diga o que é cada coluna')).toBeInTheDocument()
})

it('cria a primeira conta sem sair da tela', async () => {
  let contas: unknown[] = []
  abrir({
    'GET /api/contas': () => [200, contas],
    'POST /api/contas': () => {
      contas = [BANCO]
      return [201, BANCO]
    },
  })
  await clicar('Criar conta')
  await userEvent.type(within(screen.getByRole('dialog')).getByLabelText('Nome'), 'Banco{Enter}')
  expect(await screen.findByLabelText('Conta deste extrato')).toHaveDisplayValue('Banco')
})

it('ignora a análise atrasada de um arquivo anterior', async () => {
  const atrasada = respostaPresa()
  abrir({
    'POST /api/importacoes/analise': ({ partes }) =>
      partes?.arquivo.name === 'antigo.csv' ? atrasada.espera : [200, { ...ANALISE, colunas: ['Dia', 'Texto', 'Total'] }],
  })
  await escolher(extrato('antigo.csv'))
  await escolher(extrato('novo.csv'))
  await titulo('Diga o que é cada coluna')
  atrasada.liberar(200, ANALISE)
  await new Promise((resolver) => setTimeout(resolver, 20))
  expect(screen.getByText('novo.csv')).toBeInTheDocument()
  expect(screen.getByLabelText('Data')).toHaveDisplayValue('Dia')
})

it('volta sem perder as marcações e refaz a prévia quando o layout muda', async () => {
  const api = abrir()
  await irAtePrevia()
  await userEvent.click(screen.getByRole('checkbox', { name: /linha 2/ }))
  await clicar('Voltar')
  await clicar('Ver a prévia')
  expect(await screen.findByRole('checkbox', { name: /linha 2/ })).not.toBeChecked()
  expect(api.enviados('POST /api/importacoes/previa')).toHaveLength(1)

  await clicar('Voltar')
  await userEvent.click(screen.getByRole('checkbox', { name: /Inverter o sinal/ }))
  await clicar('Ver a prévia')
  expect(await screen.findByRole('checkbox', { name: /linha 2/ })).toBeChecked()
  expect(api.enviados('POST /api/importacoes/previa')).toHaveLength(2)
})

it('relê o arquivo com o separador escolhido', async () => {
  const lido: AnaliseCsv = {
    ...ANALISE,
    colunas: ['Dia', 'Texto', 'Total'],
    amostra: [['01/12/2026', 'A, B', '1.50']],
    sugestao: { ...LAYOUT, separador: 'VIRGULA', decimal: 'PONTO', colunaData: null },
  }
  const api = abrir({ 'POST /api/importacoes/analise': (pedido) => [200, fixado(pedido) ? lido : ANALISE] })
  await escolher(extrato('v.csv', 'Dia,Texto,Total\n01/12/2026,"A, B",1.50\n'))
  await userEvent.selectOptions(await screen.findByLabelText('O que separa as colunas'), 'VIRGULA')
  expect(await screen.findByRole('cell', { name: 'A, B' })).toBeInTheDocument()
  expect(api.enviados('POST /api/importacoes/analise')[1]?.partes?.dados).toEqual({ separador: 'VIRGULA', temCabecalho: null })
  expect(screen.getByLabelText('Data')).toHaveValue('')
  await clicar('Ver a prévia')
  expect(screen.getByLabelText('Data')).toHaveAccessibleDescription('Escolha a coluna da data.')
  expect(screen.getByLabelText('Data')).toHaveFocus()
})

it('aplica o perfil do arquivo e salva um novo', async () => {
  const perfis = [PERFIL]
  const api = abrir({
    'POST /api/importacoes/analise': () => [200, { ...ANALISE, perfilId: 7 }],
    'GET /api/importacoes/perfis': () => [200, perfis],
    'GET /api/importacoes/perfis/7': () => [200, PERFIL],
    'POST /api/importacoes/perfis': () => {
      perfis.push({ ...PERFIL, id: 8, nome: 'Outro' })
      return [201, perfis[1]]
    },
  })
  await escolher()
  expect(await screen.findByText(/Usamos o perfil “Banco X”/)).toBeInTheDocument()
  expect(screen.getByRole('checkbox', { name: /Inverter o sinal/ })).toBeChecked()

  await clicar(/Salvar estas escolhas/)
  await userEvent.type(screen.getByLabelText('Nome do perfil'), 'Outro{Enter}')
  expect(await screen.findByText('Perfil “Outro” salvo.')).toBeInTheDocument()
  expect(screen.getByLabelText('Perfil salvo')).toHaveDisplayValue('Outro')
  expect(api.enviados('POST /api/importacoes/perfis')[0]?.corpo).toEqual({
    nome: 'Outro',
    layout: PERFIL.layout,
    cabecalho: ['Data', 'Histórico', 'Valor'],
  })
})

it('mostra o erro da API no campo do layout e no do arquivo', async () => {
  const mensagem = 'O arquivo não tem esta coluna.'
  const api = abrir({
    'POST /api/importacoes/previa': () => [400, { detail: 'Inválido.', erros: [{ campo: 'layout.colunaValor', mensagem }] }],
  })
  await escolher()
  await clicar('Ver a prévia')
  await waitFor(() => expect(screen.getByLabelText('Valor')).toHaveAccessibleDescription(mensagem))
  expect(screen.getByLabelText('Valor')).toHaveFocus()

  api.rotas['POST /api/importacoes/previa'] = () => [413, { detail: 'Grande.' }]
  await clicar('Ver a prévia')
  await waitFor(() => expect(screen.getByLabelText(/Arquivo do extrato/)).toHaveAccessibleDescription(/grande demais/))
})

it('avisa quando o arquivo muda no disco entre os passos', async () => {
  const arquivo = extrato()
  const api = abrir()
  await escolher(arquivo)
  await titulo('Diga o que é cada coluna')
  arquivo.arrayBuffer = () => Promise.reject(new DOMException('mudou', 'NotReadableError'))
  await clicar('Ver a prévia')
  expect(await screen.findByText(/alterado ou apagado do computador/)).toBeInTheDocument()
  expect(api.enviados('POST /api/importacoes/previa')).toHaveLength(0)
})

it('mantém as marcações entre páginas e filtros', async () => {
  const muitas = Array.from({ length: 120 }, (_, i) => linha(i + 2))
  abrir({ 'POST /api/importacoes/previa': () => [200, previa([...muitas, linha(200, { situacao: 'DUPLICADA' })])] })
  await irAtePrevia()
  expect(screen.getAllByRole('checkbox')).toHaveLength(50)
  await userEvent.click(screen.getByRole('checkbox', { name: /linha 2,/ }))
  await clicar('Próxima')
  await userEvent.click(screen.getByRole('checkbox', { name: /linha 52,/ }))
  await clicar(/Duplicadas/)
  expect(screen.queryAllByRole('checkbox')).toHaveLength(0)
  await clicar(/Novas/)
  expect(screen.getByRole('checkbox', { name: /linha 2,/ })).not.toBeChecked()
  expect(screen.getByRole('button', { name: 'Importar 118 transações' })).toBeEnabled()
  await clicar('Desmarcar todas')
  expect(screen.getByRole('button', { name: 'Importar 0 transações' })).toBeDisabled()
})

it('pede uma nova prévia quando a gravação fica sem resposta', async () => {
  const api = abrir({ 'POST /api/importacoes': () => Promise.reject(new TypeError('Failed to fetch')) })
  await irAtePrevia()
  await clicar('Importar 2 transações')
  expect(await screen.findByRole('alert')).toHaveTextContent(/pode ter sido gravada.*aparece como duplicado/)
  api.rotas['POST /api/importacoes/previa'] = () => [200, previa([linha(2, { situacao: 'DUPLICADA' })])]
  await clicar('Refazer a prévia')
  expect(await screen.findByText('Nenhuma transação nova neste arquivo.')).toBeInTheDocument()
  expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  expect(api.enviados('POST /api/importacoes')).toHaveLength(1)
})

it('explica quando gravou menos do que a prévia mostrou e atualiza as transações', async () => {
  window.location.hash = '#/'
  const api = abrir({
    'GET /api/transacoes': () => [200, pagina([])],
    'POST /api/importacoes': () => [201, { gravadas: 0, duplicadas: 3, erros: 1, ignoradas: 0 }],
  })
  await userEvent.click(await screen.findByRole('link', { name: 'Importar um extrato' }))
  await irAtePrevia()
  await clicar('Importar 2 transações')
  expect(await screen.findByText(/Você ia gravar 2 transações, mas nenhuma foi gravada/)).toHaveTextContent(/por outra aba/)
  const antes = api.enviados('GET /api/transacoes').length
  await userEvent.click(screen.getByRole('link', { name: 'Ver transações' }))
  await waitFor(() => expect(api.enviados('GET /api/transacoes')).toHaveLength(antes + 1))
})

it('começa do zero para outra pessoa', async () => {
  abrir()
  await irAtePrevia()
  sair()
  await screen.findByLabelText('E-mail')
  iniciarSessao(BIA)
  await userEvent.click(await screen.findByRole('link', { name: 'Importar' }))
  expect(await titulo('Escolha a conta e o arquivo')).toBeInTheDocument()
  expect(screen.queryByText('extrato.csv')).not.toBeInTheDocument()
})
