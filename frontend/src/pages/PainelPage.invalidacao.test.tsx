import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '../test/usuario'
import { beforeEach, describe, expect, it } from 'vitest'
import { iniciarSessao } from '../api/sessao'
import { ANA, LAZER, MERCADO, orcamento, PADARIA, pagina, resumo, type Resposta, type Rotas } from '../test/api'
import { abrir, clicar, irAtePrevia, semRede, titulo } from '../test/importacao'
import { BLOCOS, ORCAMENTOS, RESUMO, TRANSACOES } from '../test/painel'

/** Muda a cada gravação: os números da API são outros depois dela. */
let gravou: boolean
let nomeDaCategoria: string

beforeEach(() => {
  gravou = false
  nomeDaCategoria = MERCADO.nome
  iniciarSessao(ANA)
  window.location.hash = '#/'
})

const dialogo = () => within(screen.getByRole('dialog'))
const irPara = (name: string) => userEvent.click(screen.getByRole('link', { name }))
const gravar = (resposta: Resposta) => () => {
  gravou = true
  return resposta
}

function abrirTudo(rotas: Rotas = {}) {
  const categoria = () => ({ id: 1, nome: nomeDaCategoria })
  return abrir({
    [RESUMO]: () => [200, resumo({ despesasCentavos: gravou ? 22_200 : 11_100 })],
    [ORCAMENTOS]: () => [200, [orcamento({ categoria: categoria(), gastoCentavos: gravou ? 22_200 : 11_100 })]],
    [TRANSACOES]: () => [200, pagina([PADARIA])],
    'GET /api/categorias': () => [200, [LAZER, categoria()]],
    'GET /api/regras': () => [200, [{ id: 3, texto: 'padaria', prioridade: 100, categoria: categoria() }]],
    'GET /api/transacoes/9': () => [200, PADARIA],
    'POST /api/importacoes': gravar([201, { gravadas: 2, duplicadas: 1, erros: 1, ignoradas: 0 }]),
    'POST /api/transacoes': gravar([201, PADARIA]),
    'PUT /api/transacoes/9': gravar([200, { ...PADARIA, descricao: 'Padaria nova' }]),
    'DELETE /api/transacoes/9': gravar([204]),
    'POST /api/regras/reaplicar': gravar([200, { analisadas: 3, alteradas: 1 }]),
    'PUT /api/categorias/1': () => {
      nomeDaCategoria = 'Feira'
      return gravar([200, { id: 1, nome: 'Feira' }])()
    },
    'DELETE /api/categorias/1': gravar([204]),
    ...rotas,
  })
}

async function lancar() {
  await irPara('Transações')
  await waitFor(() => expect(screen.getByRole('button', { name: 'Lançar transação' })).toBeEnabled())
  await clicar('Lançar transação')
  await userEvent.type(dialogo().getByLabelText('Valor em reais'), '111')
  await userEvent.type(dialogo().getByLabelText('Descrição'), 'Pão{Enter}')
}

const ACOES: [string, () => Promise<unknown>][] = [
  [
    'importar um extrato',
    async () => {
      await irPara('Importar')
      await irAtePrevia()
      await clicar('Importar 2 transações')
      await titulo('2 transações importadas')
    },
  ],
  [
    'lançar uma transação',
    async () => {
      await lancar()
      await screen.findByText('Despesa lançada em Mercado.')
    },
  ],
  [
    'editar uma transação',
    async () => {
      await irPara('Transações')
      await clicar('Editar Padaria')
      await userEvent.type(dialogo().getByLabelText('Descrição'), ' nova{Enter}')
      await screen.findByText('Transação alterada.')
    },
  ],
  [
    'apagar uma transação',
    async () => {
      await irPara('Transações')
      await clicar('Apagar Padaria')
      await userEvent.click(dialogo().getByRole('button', { name: 'Apagar' }))
      await screen.findByText('Transação apagada.')
    },
  ],
  [
    'reaplicar as regras',
    async () => {
      await irPara('Regras')
      await clicar('Reaplicar às transações antigas')
      await screen.findByText('3 transações analisadas, 1 alterada.')
    },
  ],
  [
    'renomear uma categoria',
    async () => {
      await irPara('Categorias')
      await clicar('Renomear Mercado')
      await userEvent.clear(dialogo().getByLabelText('Nome'))
      await userEvent.type(dialogo().getByLabelText('Nome'), 'Feira{Enter}')
      await screen.findByText('Categoria renomeada.')
    },
  ],
  [
    'apagar uma categoria',
    async () => {
      await irPara('Categorias')
      await clicar('Apagar Mercado')
      await userEvent.click(dialogo().getByRole('button', { name: 'Apagar' }))
      await screen.findByText('Categoria apagada.')
    },
  ],
]

describe('depois de uma mudança', () => {
  it.each(ACOES)('deveAtualizarOPainel: %s', async (_, agir) => {
    const api = abrirTudo()
    await screen.findByText(/^R\$\s111,00$/)
    await agir()
    api.pedidos.length = 0
    await irPara('Painel')
    expect(await screen.findByText(/^R\$\s222,00$/)).toBeInTheDocument()
    expect(screen.getByText(/222,00 de/)).toBeInTheDocument()
    expect(screen.getAllByText(nomeDaCategoria)).not.toHaveLength(0)
    for (const [, rota] of BLOCOS) expect(api.enviados(rota), rota).toHaveLength(1)
  })

  it.each(ACOES)('deveAtualizarOsOrcamentos: %s', async (_, agir) => {
    window.location.hash = '#/orcamentos'
    abrirTudo()
    await screen.findByText(/111,00 de/)
    await agir()
    await irPara('Orçamentos')
    expect(await screen.findByText(/222,00 de/)).toBeInTheDocument()
    expect(screen.getByText(nomeDaCategoria)).toBeInTheDocument()
    expect(screen.queryByText(/111,00 de/)).not.toBeInTheDocument()
  })
})

it('deveAtualizarOPainelMesmoSemSaberSeALancamentoFoiGravado', async () => {
  abrirTudo({
    'POST /api/transacoes': () => {
      gravou = true
      return semRede()
    },
  })
  await screen.findByText(/^R\$\s111,00$/)
  await lancar()
  expect(await dialogo().findByRole('alert')).toHaveTextContent('pode ter sido gravada')
  await userEvent.click(dialogo().getByRole('button', { name: 'Cancelar' }))
  await irPara('Painel')
  expect(await screen.findByText(/^R\$\s222,00$/)).toBeInTheDocument()
})

it('deveSairDoComecoDepoisDaPrimeiraTransacao', async () => {
  abrirTudo({ [TRANSACOES]: () => [200, pagina(gravou ? [PADARIA] : [])] })
  await screen.findByText('Nenhuma transação ainda')
  await lancar()
  await screen.findByText('Despesa lançada em Mercado.')
  await irPara('Painel')
  expect(await screen.findByText(/^R\$\s222,00$/)).toBeInTheDocument()
  expect(screen.queryByText('Nenhuma transação ainda')).not.toBeInTheDocument()
})

it('naoDeveBuscarOsRelatoriosDeNovoQuandoSoUmaMetaMuda', async () => {
  const api = abrirTudo({
    'GET /api/metas': () => [200, []],
    'POST /api/metas': () => [201, { id: 1, nome: 'Reserva', valorAlvoCentavos: 100, valorGuardadoCentavos: 0 }],
  })
  await screen.findByText(/^R\$\s111,00$/)
  await irPara('Metas')
  await clicar('Nova meta')
  await userEvent.type(dialogo().getByLabelText('Nome'), 'Reserva')
  await userEvent.type(dialogo().getByLabelText('Quanto quer juntar'), '1')
  await userEvent.type(dialogo().getByLabelText('Prazo'), '2099-01-01{Enter}')
  await screen.findByText('Meta criada.')
  await irPara('Painel')
  await screen.findByText(/^R\$\s111,00$/)
  for (const [, rota] of BLOCOS) expect(api.enviados(rota), rota).toHaveLength(1)
})
