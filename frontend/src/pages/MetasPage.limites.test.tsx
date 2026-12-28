import { act, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '../test/usuario'
import { beforeEach, describe, expect, it } from 'vitest'
import { iniciarSessao } from '../api/sessao'
import type { Meta } from '../api/tipos'
import { App } from '../App'
import { ANA, meta, respostaPresa, simularApi, type Rotas } from '../test/api'
import { recusa, semRede } from '../test/importacao'

const LISTAR = 'GET /api/metas'
const BUSCAR = 'GET /api/metas/1'
const CRIAR = 'POST /api/metas'
const ALTERAR = 'PUT /api/metas/1'
const TETO = 1_000_000_000_000

let lista: Meta[]

beforeEach(() => {
  lista = [meta()]
  iniciarSessao(ANA)
  window.location.hash = '#/metas'
})

const dialogo = () => within(screen.getByRole('dialog'))
const clicar = async (name: string) => userEvent.click(await screen.findByRole('button', { name }))
const guardado = () => dialogo().getByLabelText('Total guardado até agora')
const naoEncontrada = () => {
  lista = []
  return [404, { detail: 'Meta não encontrada.' }] as [number, unknown]
}

function abrir(rotas: Rotas = {}) {
  const api = simularApi({
    [LISTAR]: () => [200, lista],
    [BUSCAR]: () => [200, lista[0]],
    [ALTERAR]: ({ corpo }) => {
      lista = [{ ...lista[0]!, ...(corpo as Partial<Meta>) }]
      return [200, lista[0]]
    },
    ...rotas,
  })
  render(<App />)
  return api
}

async function preencherNova({ nome = 'Reserva', alvo = '10', prazo = '2027-12-31' } = {}) {
  await clicar('Nova meta')
  await userEvent.type(dialogo().getByLabelText('Nome'), nome)
  await userEvent.type(dialogo().getByLabelText('Quanto quer juntar'), alvo)
  await userEvent.type(dialogo().getByLabelText('Prazo'), prazo)
}

async function guardar(valor: string) {
  await clicar('Atualizar valor guardado em Viagem')
  await userEvent.clear(guardado())
  if (valor) await userEvent.type(guardado(), valor)
  await userEvent.keyboard('{Enter}')
}

describe('situação', () => {
  it('deveMostrarAMetaVencidaEDeixarEditarSemTrocarOPrazo', async () => {
    lista = [meta({ prazo: '2020-02-29', situacao: 'ATRASADA' })]
    const api = abrir()
    expect((await screen.findByText('Viagem')).closest('li')).toHaveTextContent(/Atrasada.*Falta.*Prazo: 29\/02\/2020/)
    await clicar('Editar Viagem')
    expect(dialogo().getByLabelText('Prazo')).toHaveAttribute('min', '1900-01-01')
    await userEvent.type(dialogo().getByLabelText('Nome'), ' 2{Enter}')
    expect(await screen.findByText('Meta alterada.')).toBeInTheDocument()
    expect(api.enviados(ALTERAR)[0]?.corpo).toMatchObject({ nome: 'Viagem 2', prazo: '2020-02-29' })
  })

  it('deveMostrarAcimaDe100PorCentoSemABarraPassarDoFim', async () => {
    lista = [meta({ valorGuardadoCentavos: 1_250_000, percentual: 250, situacao: 'CONCLUIDA', prazo: '2020-01-01' })]
    abrir()
    const item = (await screen.findByText('Viagem')).closest('li')
    expect(item).toHaveTextContent(/Concluída.*12\.500,00 de.*5\.000,00 \(250%\).*7\.500,00 além da meta/)
    expect(item).not.toHaveTextContent('Atrasada')
    expect(item?.querySelector('.progresso-barra span')).toHaveStyle({ width: '100%' })
  })
})

describe('recusas da API', () => {
  it('deveMostrarOTetoDeMetasSemPerderOQueFoiDigitado', async () => {
    const api = abrir({ [CRIAR]: () => [409, { detail: 'Você já tem 50 metas.' }] })
    await preencherNova()
    await userEvent.keyboard('{Enter}')
    expect(await dialogo().findByRole('alert')).toHaveTextContent('Você já tem 50 metas.')
    expect(dialogo().getByLabelText('Nome')).toHaveValue('Reserva')
    expect(dialogo().getByLabelText('Prazo')).toHaveValue('2027-12-31')
    // O 409 indica que a lista mudou em outro lugar.
    await waitFor(() => expect(api.enviados(LISTAR)).toHaveLength(2))
  })

  it('deveMostrarCadaErroNoSeuCampoELevarAoPrimeiro', async () => {
    abrir({
      [CRIAR]: () => [
        400,
        {
          detail: 'Inválido.',
          erros: [
            { campo: 'prazo', mensagem: 'O prazo já passou.' },
            { campo: 'valorAlvoCentavos', mensagem: 'Alvo recusado.' },
          ],
        },
      ],
    })
    await preencherNova({ prazo: '2020-01-01' })
    await userEvent.keyboard('{Enter}')
    await waitFor(() => expect(dialogo().getByLabelText('Prazo')).toHaveAccessibleDescription('O prazo já passou.'))
    expect(dialogo().getByLabelText('Quanto quer juntar')).toHaveAccessibleDescription('Alvo recusado.')
    expect(dialogo().getByLabelText('Quanto quer juntar')).toHaveFocus()
    expect(dialogo().queryByRole('alert')).not.toBeInTheDocument()
  })

  it('deveMostrarForaDoCampoO400DoPrazoAoAtualizarOGuardado', async () => {
    abrir({ [ALTERAR]: () => recusa('prazo', 'Prazo recusado.') })
    await guardar('20')
    expect(await dialogo().findByRole('alert')).toHaveTextContent('Prazo recusado.')
  })

  it.each([
    ['ao ler', { [BUSCAR]: naoEncontrada }, 0],
    ['ao gravar', { [ALTERAR]: naoEncontrada }, 1],
  ])('deveTirarDaListaAMetaApagadaEmOutraAba: %s', async (_, rotas, gravacoes) => {
    const api = abrir(rotas)
    await guardar('20')
    expect(await dialogo().findByRole('alert')).toHaveTextContent('Meta não encontrada.')
    expect(await screen.findByText('Nenhuma meta ainda')).toBeInTheDocument()
    expect(api.enviados(ALTERAR)).toHaveLength(gravacoes)
    await userEvent.click(dialogo().getByRole('button', { name: 'Cancelar' }))
    await waitFor(() => expect(screen.getByRole('heading', { level: 1 })).toHaveFocus())
  })
})

describe('valores nas pontas', () => {
  it('deveAceitarOTetoNoAlvo', async () => {
    const api = abrir({ [CRIAR]: () => [201, meta({ id: 2 })] })
    await preencherNova({ alvo: '10.000.000.000,00' })
    await userEvent.keyboard('{Enter}')
    await screen.findByText('Meta criada.')
    expect(api.enviados(CRIAR)[0]?.corpo).toMatchObject({ valorAlvoCentavos: TETO, valorGuardadoCentavos: 0 })
  })

  it('deveRecusarUmCentavoAcimaDoTetoEAlvoZero', async () => {
    const api = abrir()
    await preencherNova({ alvo: '10.000.000.000,01' })
    await userEvent.keyboard('{Enter}')
    const alvo = dialogo().getByLabelText('Quanto quer juntar')
    expect(alvo).toHaveAccessibleDescription('O valor não pode passar de R$ 10 bilhões.')
    await userEvent.clear(alvo)
    await userEvent.type(alvo, '0{Enter}')
    expect(alvo).toHaveAccessibleDescription('O valor precisa ser maior que zero.')
    expect(api.enviados(CRIAR)).toHaveLength(0)
  })

  it.each([
    ['0', 0],
    ['10.000.000.000', TETO],
  ])('deveGuardar %s', async (valor, valorGuardadoCentavos) => {
    const api = abrir()
    await guardar(valor)
    expect(await screen.findByText('Valor guardado em Viagem atualizado.')).toBeInTheDocument()
    expect(api.enviados(ALTERAR)[0]?.corpo).toMatchObject({ valorGuardadoCentavos })
  })

  it.each([
    ['', 'Informe o valor.'],
    ['-1', 'Digite o valor sem sinal.'],
    ['10.000.000.000,01', 'O valor não pode passar de R$ 10 bilhões.'],
  ])('naoDeveGuardar "%s"', async (valor, mensagem) => {
    const api = abrir()
    await guardar(valor)
    expect(guardado()).toHaveAccessibleDescription(mensagem)
    expect(api.enviados(BUSCAR)).toHaveLength(0)
  })

  it('deveAbrirAMetaNoTetoSemPerderPrecisao', async () => {
    lista = [meta({ valorAlvoCentavos: TETO, valorGuardadoCentavos: TETO - 1, percentual: 99 })]
    abrir()
    expect((await screen.findByText('Viagem')).closest('li')).toHaveTextContent(
      /9\.999\.999\.999,99 de.*10\.000\.000\.000,00 \(99%\).*Falta.*0,01/,
    )
    await clicar('Editar Viagem')
    expect(dialogo().getByLabelText('Quanto quer juntar')).toHaveValue('10000000000,00')
    expect(dialogo().getByLabelText('Quanto já guardou')).toHaveValue('9999999999,99')
  })
})

describe('mudança feita em outra aba', () => {
  it('deveGuardarSemDesfazerNomeAlvoNemPrazoNovos', async () => {
    const api = abrir()
    await clicar('Atualizar valor guardado em Viagem')
    lista = [meta({ nome: 'Viagem longa', valorAlvoCentavos: 900_000, prazo: '2028-01-31' })]
    await userEvent.clear(guardado())
    await userEvent.type(guardado(), '30{Enter}')
    expect(await screen.findByText('Valor guardado em Viagem longa atualizado.')).toBeInTheDocument()
    expect(api.enviados(ALTERAR).map(({ corpo }) => corpo)).toEqual([
      { nome: 'Viagem longa', valorAlvoCentavos: 900_000, valorGuardadoCentavos: 3_000, prazo: '2028-01-31' },
    ])
  })
})

describe('editar uma meta que mudou em outra aba', () => {
  const NA_OUTRA_ABA = { valorGuardadoCentavos: 300_000, valorAlvoCentavos: 900_000, prazo: '2028-01-31' }

  it('deveEnviarSoOQueAPessoaMudouEManterOResto', async () => {
    const api = abrir()
    await clicar('Editar Viagem')
    lista = [meta(NA_OUTRA_ABA)]
    await userEvent.type(dialogo().getByLabelText('Nome'), ' longa{Enter}')
    expect(await screen.findByText('Meta alterada.')).toBeInTheDocument()
    expect(api.enviados(ALTERAR).map(({ corpo }) => corpo)).toEqual([{ nome: 'Viagem longa', ...NA_OUTRA_ABA }])
  })

  it.each([
    ['Quanto quer juntar', '7.000', { valorAlvoCentavos: 700_000 }],
    ['Quanto já guardou', '0', { valorGuardadoCentavos: 0 }],
    ['Prazo', '2029-05-31', { prazo: '2029-05-31' }],
  ])('deveValerOQueFoiDigitadoEm "%s"', async (campo, valor, mudanca) => {
    const api = abrir()
    await clicar('Editar Viagem')
    lista = [meta({ nome: 'Outro nome', ...NA_OUTRA_ABA })]
    await userEvent.clear(dialogo().getByLabelText(campo))
    await userEvent.type(dialogo().getByLabelText(campo), valor)
    await userEvent.click(dialogo().getByRole('button', { name: 'Salvar' }))
    await screen.findByText('Meta alterada.')
    expect(api.enviados(ALTERAR)[0]?.corpo).toEqual({ nome: 'Outro nome', ...NA_OUTRA_ABA, ...mudanca })
  })

  it('deveAvisarSemGravarQuandoAMetaFoiApagada', async () => {
    const api = abrir({ [BUSCAR]: naoEncontrada })
    await clicar('Editar Viagem')
    await userEvent.type(dialogo().getByLabelText('Nome'), ' longa{Enter}')
    expect(await dialogo().findByRole('alert')).toHaveTextContent('Meta não encontrada.')
    expect(await screen.findByText('Nenhuma meta ainda')).toBeInTheDocument()
    expect(api.enviados(ALTERAR)).toHaveLength(0)
  })

  it('deveAvisarSemGravarQuandoABuscaFalhaEAceitarOutraTentativa', async () => {
    const api = abrir({ [BUSCAR]: semRede })
    await clicar('Editar Viagem')
    await userEvent.type(dialogo().getByLabelText('Nome'), ' longa{Enter}')
    expect(await dialogo().findByRole('alert')).toHaveTextContent('Não foi possível falar com o servidor.')
    expect(api.enviados(ALTERAR)).toHaveLength(0)
    expect(dialogo().getByLabelText('Nome')).toHaveValue('Viagem longa')

    api.rotas[BUSCAR] = () => [200, lista[0]]
    await userEvent.click(dialogo().getByRole('button', { name: 'Salvar' }))
    expect(await screen.findByText('Meta alterada.')).toBeInTheDocument()
    expect(api.enviados(ALTERAR)).toHaveLength(1)
  })
})

describe('envio', () => {
  it('deveGravarUmaVezNoCliqueDuplo', async () => {
    const presa = respostaPresa()
    const api = abrir({ [ALTERAR]: () => presa.espera })
    await clicar('Atualizar valor guardado em Viagem')
    await userEvent.dblClick(dialogo().getByRole('button', { name: 'Salvar' }))
    await waitFor(() => expect(api.enviados(ALTERAR)).toHaveLength(1))
    await act(async () => presa.liberar(200, meta()))
    await screen.findByText('Valor guardado em Viagem atualizado.')
    expect(api.enviados(BUSCAR)).toHaveLength(1)
    expect(api.enviados(ALTERAR)).toHaveLength(1)
  })

  it('deveCriarUmaVezQuandoOSegundoCliqueChegaAntesDaTelaMudar', async () => {
    const api = abrir({ [CRIAR]: () => [201, meta({ id: 2 })] })
    await preencherNova()
    const botao = dialogo().getByRole('button', { name: 'Criar meta' })
    // Dentro do mesmo act, o botão ainda não foi desativado no segundo clique.
    act(() => {
      botao.click()
      botao.click()
    })
    expect(await screen.findByText('Meta criada.')).toBeInTheDocument()
    expect(api.enviados(CRIAR)).toHaveLength(1)
  })

  it('deveAtualizarAListaQuandoAGravacaoFicaEmDuvida', async () => {
    abrir({
      [ALTERAR]: () => {
        lista = [meta({ valorGuardadoCentavos: 2_000 })]
        return semRede()
      },
    })
    await guardar('20')
    expect(await dialogo().findByRole('alert')).toHaveTextContent('pode ter sido gravada')
    await waitFor(() => expect(screen.getByText(/^R\$\s20,00 de/)).toBeInTheDocument())
  })
})
