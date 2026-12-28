import { expect, it, vi } from 'vitest'
import { extrato, LAYOUT } from '../test/importacao'
import { simularApi, type Resposta } from '../test/api'
import * as recursos from './recursos'
import { servidor } from './servidor'
import type { ImportacaoRequest } from './tipos'

const { categorias, contas, importacoes, metas, orcamentos, perfis, regras, relatorios, transacoes } = recursos
/** Só importa a resposta: o corpo enviado não muda nada aqui. */
const CORPO = {} as never
const importacao = { contaId: 5, layout: LAYOUT } as unknown as ImportacaoRequest

const CHAMADAS: [string, () => Promise<unknown>][] = [
  ...Object.entries({ categorias, contas, metas, regras, transacoes, perfis, orcamentos }).flatMap(
    ([nome, recurso]): [string, () => Promise<unknown>][] => [
      [`${nome}.listar`, () => (recurso.listar as (...partes: unknown[]) => Promise<unknown>)()],
      [`${nome}.criar`, () => recurso.criar(CORPO)],
      [`${nome}.alterar`, () => recurso.alterar(1, CORPO)],
      [`${nome}.excluir`, () => recurso.excluir(1)],
    ],
  ),
  ['transacoes.existem', () => transacoes.existem()],
  ['transacoes.buscar', () => transacoes.buscar(1)],
  ['perfis.buscar', () => perfis.buscar(1)],
  ['metas.mudar', () => metas.mudar(1, {})],
  ['regras.reaplicar', () => regras.reaplicar()],
  ['orcamentos.copiar', () => orcamentos.copiar('2026-12')],
  ['importacoes.analisar', () => importacoes.analisar(extrato())],
  ['importacoes.prever', () => importacoes.prever(extrato(), importacao)],
  ['importacoes.gravar', () => importacoes.gravar(extrato(), importacao)],
  ...Object.entries(relatorios).map(([nome, pedir]): [string, () => Promise<unknown>] => [
    `relatorios.${nome}`,
    () => pedir('2026-12'),
  ]),
]

it.each(CHAMADAS)('%s mostra a mensagem da API no 429 e no 503, sem repetir nem achar que o servidor dorme', async (_, chamar) => {
  const api = simularApi()
  const casos: [Resposta, string][] = [
    [[429, { detail: 'Muitos pedidos.' }, { 'Retry-After': '30' }], 'Muitos pedidos. Você pode tentar de novo em 1 minuto.'],
    [[503, { detail: 'A demonstração está cheia.' }], 'A demonstração está cheia.'],
  ]
  for (const [resposta, message] of casos) {
    vi.mocked(fetch).mockClear()
    vi.mocked(fetch).mockImplementation(async () => new Response(JSON.stringify(resposta[1]), { status: resposta[0], headers: resposta[2] }))
    await expect(chamar()).rejects.toMatchObject({ status: resposta[0], message })
    expect(fetch).toHaveBeenCalledOnce()
    expect(servidor.estado()).toBe('normal')
  }
  expect(api.pedidos).toHaveLength(0)
})
