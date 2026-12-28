import { useQueryClient } from '@tanstack/react-query'
import { useEffect, useReducer } from 'react'
import { ErroApi } from '../api/erros'
import { importacoes, perfis } from '../api/recursos'
import type { LayoutCsv, LeituraFixada, Perfil, Separador } from '../api/tipos'
import { copiaConferida, copiar, lerArquivo, problemaNoArquivo } from '../utils/arquivos'
import { gravacaoFicouIncerta } from '../utils/errosDaImportacao'
import { INICIAL, type MudancaDeLayout, type PerfilSugerido } from '../utils/estadoDaImportacao'
import { separarErros } from '../utils/formularios'
import { reduzir } from '../utils/importacao'
import { numerosAIgnorar } from '../utils/previa'
import { useContas } from './consultas'
import { useAcao } from './useAcao'
import { useEnvioMaisRecente } from './useEnvioMaisRecente'

interface PedidoDePrevia {
  arquivo: File
  conteudo: Uint8Array<ArrayBuffer>
  contaId: number
  layout: LayoutCsv
}

interface PedidoDeReleitura {
  arquivo: File
  conteudo: Uint8Array<ArrayBuffer>
  leitura: LeituraFixada
  /** O perfil escolhido, quando é ele que pede outra leitura. */
  perfil?: Perfil
}

/** Sem o perfil ainda dá para seguir com a sugestão da análise, desde que a pessoa saiba. */
async function buscarSugerido(id: number | null, signal: AbortSignal): Promise<PerfilSugerido> {
  if (id === null) return { perfil: null, perfilFalhou: false }
  return perfis.buscar(id, signal).then(
    (perfil) => ({ perfil, perfilFalhou: false }),
    () => ({ perfil: null, perfilFalhou: true }),
  )
}

async function analisar(arquivo: File, signal: AbortSignal) {
  const conteudo = await lerArquivo(arquivo)
  signal.throwIfAborted()
  const analise = await importacoes.analisar(copiar(arquivo, conteudo), undefined, signal)
  return { conteudo, analise, ...(await buscarSugerido(analise.perfilId, signal)) }
}

/** Usa o conteúdo já lido; se o arquivo mudou no disco, a prévia avisa. */
async function reler({ arquivo, conteudo, leitura, perfil }: PedidoDeReleitura, signal: AbortSignal) {
  const analise = await importacoes.analisar(copiar(arquivo, conteudo), leitura, signal)
  const sugerido = perfil ? { perfil, perfilFalhou: false } : await buscarSugerido(analise.perfilId, signal)
  return { analise, leitura, escolhido: Boolean(perfil), ...sugerido }
}

async function prever({ arquivo, conteudo, contaId, layout }: PedidoDePrevia, signal: AbortSignal) {
  const copia = await copiaConferida(arquivo, conteudo)
  signal.throwIfAborted()
  return { contaId, previa: await importacoes.prever(copia, { contaId, layout }, signal) }
}

async function gravar({ arquivo, conteudo, contaId, layout, ignorar }: PedidoDePrevia & { ignorar: number[] }) {
  return importacoes.gravar(await copiaConferida(arquivo, conteudo), { contaId, layout, ignorar })
}

/** Os passos da importação e as chamadas de cada um. A lógica dos passos está em utils/importacao. */
export function useImportacao() {
  const cliente = useQueryClient()
  const contas = useContas()
  const [estado, despachar] = useReducer(reduzir, INICIAL)

  const analise = useEnvioMaisRecente({
    enviar: analisar,
    aoConcluir: (resultado) => despachar({ tipo: 'analisado', ...resultado }),
    aoFalhar: (erro) => despachar({ tipo: 'falhou', erro }),
  })
  const releitura = useEnvioMaisRecente({
    enviar: reler,
    aoConcluir: (resultado) => despachar({ tipo: 'relido', ...resultado }),
  })
  const previa = useEnvioMaisRecente({
    enviar: prever,
    aoConcluir: (resultado) => despachar({ tipo: 'previaPronta', ...resultado }),
    aoFalhar: (erro) => {
      if (erro instanceof ErroApi && erro.status === 404) void cliente.invalidateQueries({ queryKey: ['contas'] })
      despachar({ tipo: 'falhou', erro })
    },
  })
  const gravacao = useAcao({
    enviar: gravar,
    invalida: ['transacoes'],
    confereNaFalha: ['contas'],
    aoConcluir: (numeros) => despachar({ tipo: 'gravado', numeros }),
    aoFalhar: (erro) => despachar(gravacaoFicouIncerta(erro) ? { tipo: 'gravacaoIncerta' } : { tipo: 'falhou', erro }),
  })

  // Quem só tem uma conta não precisa escolher, a não ser que a escolhida tenha sumido.
  const lista = contas.data
  const { contaId } = estado
  if (lista && contaId === null && lista.length === 1 && lista[0] && !estado.contaPerdida) {
    despachar({ tipo: 'escolherConta', contaId: lista[0].id })
  }
  // Apagada em outra aba enquanto a pessoa estava aqui.
  const emAndamento = estado.passo !== 'resultado' && !gravacao.enviando
  if (lista && contaId !== null && emAndamento && !lista.some(({ id }) => id === contaId)) {
    despachar({ tipo: 'contaSumiu' })
  }

  const { cancelar: cancelarPrevia } = previa
  const { cancelar: cancelarReleitura } = releitura
  // Sem conta, por ter sumido ou por escolha, o que estava a caminho não serve mais.
  useEffect(() => {
    if (contaId !== null) return
    cancelarPrevia()
    cancelarReleitura()
  }, [contaId, cancelarPrevia, cancelarReleitura])

  /** Toda mudança cancela a prévia e a releitura a caminho, que seriam de escolhas antigas. */
  function mudar(acao: Parameters<typeof despachar>[0]) {
    cancelarPrevia()
    cancelarReleitura()
    despachar(acao)
  }

  /** A tela só muda quando a leitura nova chega; se ela falhar, continua tudo como estava. */
  function pedirReleitura(leitura: LeituraFixada, perfil?: Perfil) {
    const { arquivo, conteudo } = estado
    if (!arquivo || !conteudo) return
    cancelarPrevia()
    releitura.executar({ arquivo, conteudo, leitura, perfil })
  }

  function abrir(arquivo: File) {
    mudar({ tipo: 'escolherArquivo', arquivo })
    analise.executar(arquivo)
  }

  function pedirPrevia(layout: LayoutCsv) {
    const { arquivo, conteudo } = estado
    if (!arquivo || !conteudo || contaId === null) return
    cancelarReleitura()
    if (estado.previa && !estado.incerta) despachar({ tipo: 'irPara', passo: 'previa' })
    else previa.executar({ arquivo, conteudo, contaId, layout })
  }

  /** Durante a releitura, a mudança seguinte parte do que já foi pedido, e não do que está na tela. */
  const fixada = releitura.enviando ? releitura.pedido?.leitura : estado.leitura

  return {
    contas,
    estado,
    releitura: {
      enviando: releitura.enviando,
      pedido: releitura.pedido,
      falha: releitura.erro ? separarErros(releitura.erro, []).geral : undefined,
      tentarDeNovo() {
        if (releitura.pedido) pedirReleitura(releitura.pedido.leitura, releitura.pedido.perfil)
      },
    },
    analisando: analise.enviando,
    prevendo: previa.enviando,
    gravando: gravacao.enviando,
    mudar,
    escolherArquivos(arquivos: readonly File[]) {
      const [arquivo] = arquivos
      if (!arquivo) return
      const problema = arquivos.length > 1 ? 'Escolha um arquivo por vez.' : problemaNoArquivo(arquivo)
      if (problema) {
        analise.cancelar()
        mudar({ tipo: 'recusarArquivo', mensagem: problema })
        return
      }
      abrir(arquivo)
    },
    continuarDoArquivo() {
      const campos: Record<string, string> = {}
      if (contaId === null) campos.contaId = 'Escolha a conta deste extrato.'
      if (!estado.arquivo) campos.arquivo = 'Escolha o arquivo do extrato.'
      if (contaId === null || !estado.arquivo) despachar({ tipo: 'mostrarErros', campos })
      else if (estado.analise) despachar({ tipo: 'irPara', passo: 'colunas' })
      else if (!analise.enviando) abrir(estado.arquivo)
    },
    mudarLayout: (mudanca: MudancaDeLayout) => mudar({ tipo: 'mudarLayout', mudanca }),
    /** O cabeçalho descoberto com o outro separador não vale para este; só o que a pessoa fixou. */
    mudarSeparador: (separador: Separador) =>
      pedirReleitura({ separador, temCabecalho: fixada?.temCabecalho ?? null }),
    mudarCabecalho: (temCabecalho: boolean) =>
      pedirReleitura({ separador: fixada?.separador ?? estado.rascunho?.separador ?? null, temCabecalho }),
    aplicarPerfil(perfil: Perfil | null) {
      if (!perfil) {
        mudar({ tipo: 'voltarASugestao' })
        return
      }
      const lida = estado.analise?.sugestao
      const { separador, temCabecalho } = perfil.layout
      if (separador === lida?.separador && temCabecalho === lida.temCabecalho) mudar({ tipo: 'aplicarPerfil', perfil })
      else pedirReleitura({ separador, temCabecalho }, perfil)
    },
    pedirPrevia,
    gravar(layout: LayoutCsv) {
      const { arquivo, conteudo } = estado
      if (!arquivo || !conteudo || contaId === null || !estado.previa || estado.incerta) return
      const ignorar = numerosAIgnorar(estado.previa, estado.ignoradas)
      gravacao.executar({ arquivo, conteudo, contaId, layout, ignorar })
    },
  }
}

export type Importacao = ReturnType<typeof useImportacao>
