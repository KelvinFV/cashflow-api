import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createElement } from 'react'
import type { AnaliseCsv, Conta, LayoutCsv, LeituraFixada, LinhaDaPrevia, Perfil, PreviaDaImportacao } from '../api/tipos'
import { App } from '../App'
import { BANCO, MERCADO, simularApi, type Pedido, type Resposta, type Rotas } from './api'

/** Dados e passos comuns aos testes da tela Importar. */
export const LAYOUT: LayoutCsv = {
  separador: 'PONTO_E_VIRGULA',
  decimal: 'VIRGULA',
  temCabecalho: true,
  colunaData: 0,
  colunaDescricao: 1,
  colunaValor: 2,
  colunaDebito: null,
  colunaCredito: null,
  inverterSinal: false,
}
export const ANALISE: AnaliseCsv = {
  colunas: ['Data', 'Histórico', 'Valor'],
  amostra: [['01/12/2026', 'PADARIA', '-12,50']],
  sugestao: LAYOUT,
  perfilId: null,
  avisos: [],
}
export const PERFIL: Perfil = {
  id: 7,
  nome: 'Banco X',
  layout: { ...LAYOUT, inverterSinal: true },
  cabecalho: ANALISE.colunas,
}
export const CARTAO: Conta = { ...BANCO, id: 6, nome: 'Cartão' }

/** O que a pessoa fixou para a releitura; undefined na primeira análise. */
export const fixado = ({ partes }: Pedido) => partes?.dados as LeituraFixada | undefined

/** Como a API: a sugestão respeita o que foi fixado. */
export function analisado(pedido: Pedido, base: AnaliseCsv = ANALISE): AnaliseCsv {
  const { separador, temCabecalho } = fixado(pedido) ?? {}
  const { sugestao } = base
  return {
    ...base,
    sugestao: {
      ...sugestao,
      separador: separador ?? sugestao.separador,
      temCabecalho: temCabecalho ?? sugestao.temCabecalho,
    },
  }
}

export function linha(numero: number, outros: Partial<LinhaDaPrevia> = {}): LinhaDaPrevia {
  return {
    numero,
    situacao: 'NOVA',
    motivo: null,
    aviso: null,
    data: '2026-12-01',
    descricao: `COMPRA ${numero}`,
    valorCentavos: -1250,
    categoria: MERCADO,
    ...outros,
  }
}

export const duplicada = (numero: number) => linha(numero, { situacao: 'DUPLICADA', motivo: 'Já existe nesta conta.' })
export const comAviso = (numero: number) =>
  linha(numero, { descricao: `SALDO ${numero}`, aviso: 'Parece um saldo, e não uma transação.', valorCentavos: 900_000 })
export const comErro = (numero: number) =>
  linha(numero, { situacao: 'ERRO', motivo: 'Data inválida.', data: null, valorCentavos: null, categoria: null })

export function previa(linhas: LinhaDaPrevia[]): PreviaDaImportacao {
  const quantas = (situacao: string) => linhas.filter((l) => l.situacao === situacao).length
  return { novas: quantas('NOVA'), duplicadas: quantas('DUPLICADA'), erros: quantas('ERRO'), linhas }
}

/** Linhas 2 e 3 novas, 4 duplicada e 5 com erro. */
export const PREVIA = previa([linha(2), linha(3), duplicada(4), comErro(5)])

export const extrato = (nome = 'extrato.csv', texto = 'Data;Histórico;Valor\n01/12/2026;PADARIA;-12,50\n') =>
  new File([texto], nome, { type: 'text/csv' })

export function abrir(rotas: Rotas = {}) {
  const api = simularApi({
    'GET /api/importacoes/perfis': () => [200, []],
    'POST /api/importacoes/analise': (pedido) => [200, analisado(pedido)],
    'POST /api/importacoes/previa': () => [200, PREVIA],
    'POST /api/importacoes': () => [201, { gravadas: 1, duplicadas: 1, erros: 1, ignoradas: 1 }],
    ...rotas,
  })
  render(createElement(App))
  return api
}

export const semRede = () => Promise.reject<Resposta>(new TypeError('Failed to fetch'))

export function recusa(campo: string, mensagem: string, status = 400): Resposta {
  return [status, { detail: 'Pedido inválido.', erros: [{ campo, mensagem }] }]
}

export const campoDoArquivo = () => screen.findByLabelText(/Arquivo do extrato/)
export const escolher = async (arquivo = extrato()) => userEvent.upload(await campoDoArquivo(), arquivo)
export const clicar = async (name: string | RegExp) => userEvent.click(await screen.findByRole('button', { name }))
export const titulo = (name: string) => screen.findByRole('heading', { level: 2, name })

export async function irAteColunas() {
  await escolher()
  await titulo('Diga o que é cada coluna')
}

export async function irAtePrevia() {
  await irAteColunas()
  await clicar('Ver a prévia')
  await titulo('Confira antes de importar')
}

/** Tempo para uma resposta atrasada chegar à tela, quando o esperado é que nada mude. */
export const respirar = () => new Promise((resolver) => setTimeout(resolver, 30))
