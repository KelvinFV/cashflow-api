import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '../test/usuario'
import { beforeEach, expect, it } from 'vitest'
import { iniciarSessao } from '../api/sessao'
import type { Orcamento } from '../api/tipos'
import { App } from '../App'
import { ANA, LAZER, orcamento, simularApi } from '../test/api'

let lista: Orcamento[]

beforeEach(() => {
  lista = [orcamento()]
  iniciarSessao(ANA)
  window.location.hash = '#/orcamentos?mes=2026-12'
})

const dialogo = () => within(screen.getByRole('dialog'))
const clicar = async (name: string) => userEvent.click(await screen.findByRole('button', { name }))

function simular() {
  return simularApi({
    'GET /api/orcamentos': ({ url }) => [200, url.searchParams.get('mes') === '2026-12' ? lista : []],
    'POST /api/orcamentos': ({ corpo }) => {
      const { limiteCentavos } = corpo as { limiteCentavos: number }
      const novo = orcamento({ id: 2, categoria: LAZER, limiteCentavos, gastoCentavos: 0, percentual: 0 })
      lista = [novo, ...lista]
      return [201, novo]
    },
    'PUT /api/orcamentos/1': ({ corpo }) => {
      lista = [orcamento({ ...(corpo as { limiteCentavos: number }), percentual: 106, situacao: 'ESTOURADO' })]
      return [200, lista[0]]
    },
    'DELETE /api/orcamentos/1': () => {
      lista = []
      return [204]
    },
    'POST /api/orcamentos/copiar': () => [200, { copiados: 3 }],
  })
}

it('cria um orçamento só com as categorias livres do mês', async () => {
  const api = simular()
  render(<App />)
  expect((await screen.findByText('Mercado')).closest('li')).toHaveTextContent(/OK.*320,00 de.*500,00 \(64%\).*Resta/)
  await waitFor(() => expect(screen.getByRole('button', { name: 'Novo orçamento' })).toBeEnabled())
  await clicar('Novo orçamento')
  const opcoes = within(dialogo().getByLabelText('Categoria')).getAllByRole('option')
  expect(opcoes.map(({ textContent }) => textContent)).toEqual(['Escolha a categoria', 'Lazer'])

  await userEvent.click(dialogo().getByRole('button', { name: 'Criar orçamento' }))
  expect(dialogo().getByLabelText('Categoria')).toHaveAccessibleDescription('Escolha a categoria.')
  await userEvent.selectOptions(dialogo().getByLabelText('Categoria'), 'Lazer')
  await userEvent.type(dialogo().getByLabelText('Limite em reais'), '1.500,50{Enter}')

  expect(await screen.findByText('Orçamento de Lazer criado.')).toBeInTheDocument()
  expect(api.enviados('POST /api/orcamentos').map(({ corpo }) => corpo)).toEqual([
    { mes: '2026-12', categoriaId: 2, limiteCentavos: 150_050 },
  ])
  expect(screen.getByText('Todas as categorias já têm orçamento neste mês.')).toBeInTheDocument()
  expect(screen.getByRole('button', { name: 'Novo orçamento' })).toBeDisabled()
})

it('muda o limite e mostra a situação em texto', async () => {
  const api = simular()
  render(<App />)
  await clicar('Mudar limite de Mercado')
  expect(dialogo().getByLabelText('Limite em reais')).toHaveValue('500,00')
  await userEvent.clear(dialogo().getByLabelText('Limite em reais'))
  await userEvent.type(dialogo().getByLabelText('Limite em reais'), '300{Enter}')

  expect(await screen.findByText('Limite de Mercado alterado.')).toBeInTheDocument()
  expect(api.enviados('PUT /api/orcamentos/1')[0]?.corpo).toEqual({ limiteCentavos: 30_000 })
  expect(screen.getByText('Estourado').closest('li')).toHaveTextContent(/Passou.*20,00/)
})

it('apaga só depois da confirmação', async () => {
  const api = simular()
  render(<App />)
  await clicar('Apagar orçamento de Mercado')
  expect(api.enviados('DELETE /api/orcamentos/1')).toHaveLength(0)
  await userEvent.click(dialogo().getByRole('button', { name: 'Apagar' }))
  expect(await screen.findByText('Orçamento apagado.')).toBeInTheDocument()
  expect(screen.getByText('Nenhum orçamento em dezembro de 2026')).toBeInTheDocument()
})

it('copia do mês anterior, diz quantos vieram e limpa o aviso ao mudar de mês', async () => {
  const api = simular()
  render(<App />)
  await clicar('Copiar de novembro de 2026')
  expect(await screen.findByText('3 orçamentos copiados de novembro de 2026.')).toBeInTheDocument()
  expect(api.enviados('POST /api/orcamentos/copiar')[0]?.corpo).toEqual({ mes: '2026-12' })
  expect(api.enviados('GET /api/orcamentos')).toHaveLength(2)

  await clicar('Mês anterior')
  expect(await screen.findByText('Nenhum orçamento em novembro de 2026')).toBeInTheDocument()
  expect(screen.queryByText(/orçamentos copiados/)).not.toBeInTheDocument()
  expect(screen.getByRole('button', { name: 'Mês anterior' })).toHaveFocus()
})

it('mostra o erro da cópia', async () => {
  const api = simular()
  api.rotas['POST /api/orcamentos/copiar'] = () => [500, { detail: 'Erro inesperado.' }]
  render(<App />)
  await clicar('Copiar de novembro de 2026')
  expect(await screen.findByRole('alert')).toHaveTextContent('Erro inesperado.')
})
