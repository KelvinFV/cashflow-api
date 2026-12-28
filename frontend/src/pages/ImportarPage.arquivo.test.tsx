import { fireEvent, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it } from 'vitest'
import { iniciarSessao } from '../api/sessao'
import { ANA, respostaPresa } from '../test/api'
import {
  abrir,
  ANALISE,
  campoDoArquivo,
  clicar,
  escolher,
  extrato,
  irAteColunas,
  irAtePrevia,
  recusa,
  respirar,
  semRede,
  titulo,
} from '../test/importacao'

const ANALISAR = 'POST /api/importacoes/analise'
const PREVER = 'POST /api/importacoes/previa'
const GRAVAR = 'POST /api/importacoes'
const MB = 1024 * 1024

beforeEach(() => {
  iniciarSessao(ANA)
  window.location.hash = '#/importar'
})

it('deveAceitarExatamente1MB', async () => {
  const api = abrir()
  await escolher(extrato('limite.csv', 'a'.repeat(MB)))
  await titulo('Diga o que é cada coluna')
  expect(api.enviados(ANALISAR)[0]?.partes?.arquivo.size).toBe(MB)
})

it('deveRecusarUmByteAcimaDe1MBSemEnviar', async () => {
  const api = abrir()
  await escolher(extrato('grande.csv', 'a'.repeat(MB + 1)))
  expect(await campoDoArquivo()).toHaveAccessibleDescription(/mais de 1 MB/)
  expect(await campoDoArquivo()).toHaveFocus()
  await respirar()
  expect(api.enviados(ANALISAR)).toHaveLength(0)
})

it('deveRecusarVariosArquivosArrastados', async () => {
  const api = abrir()
  fireEvent.drop(await campoDoArquivo(), { dataTransfer: { files: [extrato('a.csv'), extrato('b.csv')] } })
  expect(await campoDoArquivo()).toHaveAccessibleDescription(/Escolha um arquivo por vez\./)
  await respirar()
  expect(api.enviados(ANALISAR)).toHaveLength(0)
})

it('deveIgnorarQuandoNadaFoiArrastado', async () => {
  abrir()
  fireEvent.drop(await campoDoArquivo(), { dataTransfer: { files: [] } })
  expect(await campoDoArquivo()).toBeValid()
})

it('deveEsquecerOArquivoAnteriorQuandoOSeguinteERecusado', async () => {
  const api = abrir()
  await irAteColunas()
  await clicar('Voltar')
  await escolher(extrato('vazio.csv', ''))
  expect(screen.queryByText('extrato.csv')).not.toBeInTheDocument()
  await clicar('Continuar')
  expect(await campoDoArquivo()).toHaveAccessibleDescription(/Escolha o arquivo do extrato\./)
  expect(api.enviados(ANALISAR)).toHaveLength(1)
})

it('deveCancelarAAnaliseACaminhoQuandoOArquivoSeguinteERecusado', async () => {
  const presa = respostaPresa()
  abrir({ [ANALISAR]: () => presa.espera })
  await escolher()
  expect(await screen.findByRole('button', { name: 'Lendo o arquivo…' })).toBeInTheDocument()
  await escolher(extrato('vazio.csv', ''))
  presa.liberar(200, ANALISE)
  await respirar()
  expect(await titulo('Escolha a conta e o arquivo')).toBeInTheDocument()
  expect(await campoDoArquivo()).toHaveAccessibleDescription(/está vazio/)
})

it('deveAnalisarDeNovoOMesmoArquivoEscolhidoOutraVez', async () => {
  const api = abrir()
  await irAteColunas()
  await clicar('Voltar')
  const corrigido = extrato('extrato.csv', 'Data;Histórico;Valor\n02/12/2026;FEIRA;-9,00\n')
  await escolher(corrigido)
  await titulo('Diga o que é cada coluna')
  expect(api.enviados(ANALISAR)).toHaveLength(2)
  expect(await api.enviados(ANALISAR)[1]?.partes?.arquivo.text()).toContain('FEIRA')
  expect((await screen.findByRole('button', { name: 'Voltar' }))).toBeInTheDocument()
})

it('deveLimparOCampoParaONavegadorAvisarSobreOMesmoArquivo', async () => {
  abrir()
  const campo = (await campoDoArquivo()) as HTMLInputElement
  await userEvent.upload(campo, extrato('vazio.csv', ''))
  expect(campo.value).toBe('')
})

describe('conteúdo alterado no disco com o mesmo tamanho', () => {
  function alterar(arquivo: File, original: string) {
    const outro = new TextEncoder().encode(original.replace('12,50', '99,50'))
    arquivo.arrayBuffer = () => Promise.resolve(outro.buffer)
  }

  it.each([
    { passo: 'na prévia', ir: irComArquivo, botao: 'Ver a prévia', rota: PREVER },
    { passo: 'na gravação', ir: irComArquivoAtePrevia, botao: 'Importar 2 transações', rota: GRAVAR },
  ])('deveAvisarENaoEnviar $passo', async ({ ir, botao, rota }) => {
    const api = abrir()
    const arquivo = extrato()
    const original = await arquivo.text()
    await ir(arquivo)
    alterar(arquivo, original)
    await clicar(botao)
    await titulo('Escolha a conta e o arquivo')
    expect(await campoDoArquivo()).toHaveAccessibleDescription(/foi alterado ou apagado/)
    expect(await campoDoArquivo()).toHaveFocus()
    expect(api.enviados(rota)).toHaveLength(0)
  })

  async function irComArquivo(arquivo: File) {
    await escolher(arquivo)
    await titulo('Diga o que é cada coluna')
  }
  async function irComArquivoAtePrevia(arquivo: File) {
    await irComArquivo(arquivo)
    await clicar('Ver a prévia')
    await titulo('Confira antes de importar')
  }
})

it('deveExplicarQuandoOArquivoNaoPodeSerLido', async () => {
  const api = abrir()
  const arquivo = extrato()
  arquivo.arrayBuffer = () => Promise.reject(new DOMException('sumiu', 'NotFoundError'))
  await escolher(arquivo)
  await waitFor(async () => expect(await campoDoArquivo()).toHaveAccessibleDescription(/Não foi possível ler este arquivo/))
  expect(api.enviados(ANALISAR)).toHaveLength(0)
})

it.each([
  { caso: 'erro 500', falha: () => [500] as [number], mensagem: /O servidor está com problemas/ },
  { caso: 'falta de rede', falha: semRede, mensagem: /Não foi possível falar com o servidor/ },
])('deveTentarDeNovoComOMesmoArquivoDepoisDe $caso', async ({ falha, mensagem }) => {
  const api = abrir({ [ANALISAR]: falha })
  await escolher()
  expect(await screen.findByRole('alert')).toHaveTextContent(mensagem)
  expect(screen.getByText('extrato.csv')).toBeInTheDocument()

  api.rotas[ANALISAR] = () => [200, ANALISE]
  await clicar('Tentar de novo')
  expect(await titulo('Diga o que é cada coluna')).toHaveFocus()
  expect(api.enviados(ANALISAR)).toHaveLength(2)
})

it('deveMostrarNoCampoORecusadoPelaAnalise', async () => {
  const api = abrir({ [ANALISAR]: () => recusa('arquivo', 'O arquivo não é um CSV de texto.') })
  await escolher(extrato('foto.csv'))
  await waitFor(async () => expect(await campoDoArquivo()).toHaveAccessibleDescription(/não é um CSV de texto/))
  expect(await campoDoArquivo()).toHaveFocus()
  expect(screen.queryByText('foto.csv')).not.toBeInTheDocument()

  api.rotas[ANALISAR] = () => [413, { detail: 'Grande.' }]
  await escolher()
  await waitFor(async () => expect(await campoDoArquivo()).toHaveAccessibleDescription(/grande demais/))
})

it('deveManterAContaParaImportarOutroArquivo', async () => {
  abrir()
  await irAtePrevia()
  await clicar('Importar 2 transações')
  await clicar('Importar outro arquivo')
  expect(await screen.findByLabelText('Conta deste extrato')).toHaveDisplayValue('Banco')
})
