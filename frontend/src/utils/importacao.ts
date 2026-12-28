import type { AnaliseCsv, Perfil } from '../api/tipos'
import { aplicarFalha, perderConta } from './errosDaImportacao'
import {
  INICIAL,
  SEM_ARQUIVO,
  SEM_ERROS,
  SEM_PREVIA,
  type AcaoDaImportacao,
  type EstadoDaImportacao,
} from './estadoDaImportacao'
import { criarRascunho, layoutIntocado, refazerRascunho } from './layoutCsv'
import { explicarDiferenca, ignoradasDaPrevia, linhasComAviso, linhasMarcadas, linhasNovas } from './previa'

export function reduzir(estado: EstadoDaImportacao, acao: AcaoDaImportacao): EstadoDaImportacao {
  switch (acao.tipo) {
    case 'escolherConta': {
      if (acao.contaId === estado.contaId) return estado
      const campos = { ...estado.erros.campos }
      delete campos.contaId
      return {
        ...estado,
        ...SEM_PREVIA,
        contaId: acao.contaId,
        contaPerdida: estado.contaPerdida && acao.contaId === null,
        erros: { ...estado.erros, campos },
      }
    }
    case 'contaSumiu':
      return perderConta(estado)
    case 'escolherArquivo':
      return { ...estado, ...SEM_ARQUIVO, arquivo: acao.arquivo, erros: SEM_ERROS }
    case 'recusarArquivo':
      return { ...estado, ...SEM_ARQUIVO, erros: { campos: { arquivo: acao.mensagem } } }
    case 'analisado': {
      const { conteudo, analise, perfil, perfilFalhou } = acao
      return {
        ...estado,
        conteudo,
        analise,
        analiseInicial: analise,
        leitura: null,
        ...aplicarSugestao(analise, perfil, perfilFalhou),
        erros: SEM_ERROS,
        passo: estado.contaId === null ? 'arquivo' : 'colunas',
      }
    }
    case 'relido':
      return reler(estado, acao)
    case 'mudarLayout':
      if (!estado.rascunho) return estado
      return {
        ...estado,
        ...SEM_PREVIA,
        rascunho: { ...estado.rascunho, ...acao.mudanca },
        avisoDoPerfil: undefined,
        erros: SEM_ERROS,
      }
    case 'aplicarPerfil':
      return { ...estado, ...SEM_PREVIA, ...aplicarEscolhido(acao.perfil), erros: SEM_ERROS }
    case 'voltarASugestao':
      if (!estado.analiseInicial) return estado
      return {
        ...estado,
        ...SEM_PREVIA,
        analise: estado.analiseInicial,
        leitura: null,
        rascunho: criarRascunho(estado.analiseInicial.sugestao),
        perfilId: null,
        avisoDoPerfil: { tom: 'sucesso', texto: 'Voltamos à sugestão para este arquivo.' },
        erros: SEM_ERROS,
      }
    case 'perfilSalvo':
      return {
        ...estado,
        perfilId: acao.perfil.id,
        avisoDoPerfil: { tom: 'sucesso', texto: `Perfil “${acao.perfil.nome}” salvo.` },
        erros: SEM_ERROS,
      }
    case 'perfilApagado':
      return {
        ...estado,
        perfilId: null,
        avisoDoPerfil: { tom: 'sucesso', texto: 'Perfil apagado. As colunas escolhidas continuam aqui.' },
      }
    case 'mostrarErros':
      return { ...estado, erros: { campos: acao.campos } }
    case 'falhou':
      return aplicarFalha(estado, acao.erro)
    case 'irPara':
      return { ...estado, passo: acao.passo, erros: SEM_ERROS }
    case 'previaPronta':
      // As duplicadas são as desta conta: para outra, ou sem nenhuma, a prévia não vale.
      if (estado.contaId === null || acao.contaId !== estado.contaId) return estado
      return {
        ...estado,
        previa: acao.previa,
        incerta: false,
        ignoradas: ignoradasDaPrevia(acao.previa, estado.previa, estado.ignoradas),
        passo: 'previa',
        erros: SEM_ERROS,
      }
    case 'marcar': {
      const ignoradas = new Set(estado.ignoradas)
      if (acao.gravar) ignoradas.delete(acao.numero)
      else ignoradas.add(acao.numero)
      return { ...estado, ignoradas }
    }
    case 'marcarTodas': {
      if (!estado.previa) return estado
      // As com aviso só são marcadas uma a uma: em lote, um saldo entraria como transação sem ninguém notar.
      const ignoradas = acao.gravar
        ? linhasComAviso(estado.previa).filter(({ numero }) => estado.ignoradas.has(numero))
        : linhasNovas(estado.previa)
      return { ...estado, ignoradas: new Set(ignoradas.map(({ numero }) => numero)) }
    }
    case 'gravacaoIncerta':
      return { ...estado, incerta: true, erros: SEM_ERROS }
    case 'gravado': {
      const { numeros } = acao
      const { previa, ignoradas } = estado
      const diferenca = previa
        ? explicarDiferenca(numeros, previa, linhasMarcadas(previa, ignoradas).length)
        : undefined
      return { ...estado, ...SEM_ARQUIVO, passo: 'resultado', resultado: { numeros, diferenca }, erros: SEM_ERROS }
    }
    case 'recomecar':
      return { ...INICIAL, contaId: estado.contaId, contaPerdida: estado.contaPerdida }
  }
}

type Aplicado = Pick<EstadoDaImportacao, 'rascunho' | 'perfilId' | 'avisoDoPerfil'>

function aplicarEscolhido({ id, nome, layout }: Perfil): Aplicado {
  return {
    rascunho: criarRascunho(layout),
    perfilId: id,
    avisoDoPerfil: { tom: 'sucesso', texto: `Perfil “${nome}” aplicado.` },
  }
}

/** O perfil que a análise reconheceu ou, sem ele, os palpites dela. */
function aplicarSugestao({ sugestao }: AnaliseCsv, perfil: Perfil | null, perfilFalhou: boolean): Aplicado {
  if (perfil) {
    const texto = `Usamos o perfil “${perfil.nome}”, que você salvou para arquivos como este.`
    return { rascunho: criarRascunho(perfil.layout), perfilId: perfil.id, avisoDoPerfil: { tom: 'sucesso', texto } }
  }
  const texto =
    'Você tem um perfil salvo para arquivos como este, mas não deu para abri-lo. Seguimos com a sugestão: confira as colunas e o sinal dos valores.'
  return {
    rascunho: criarRascunho(sugestao),
    perfilId: null,
    avisoDoPerfil: perfilFalhou ? { tom: 'aviso', texto } : undefined,
  }
}

/** A API releu o arquivo com outro separador ou cabeçalho, ou com os do perfil escolhido. */
function reler(estado: EstadoDaImportacao, acao: AcaoDaImportacao & { tipo: 'relido' }): EstadoDaImportacao {
  const { analise, leitura, perfil, perfilFalhou, escolhido } = acao
  const { analise: anterior, rascunho, perfilId } = estado
  if (!anterior || !rascunho) return estado

  const relido = { ...estado, ...SEM_PREVIA, analise, leitura, erros: SEM_ERROS }
  if (escolhido && perfil) return { ...relido, ...aplicarEscolhido(perfil) }

  // O perfil reconhecido só entra sozinho se não desfizer o que a pessoa já escolheu.
  const outrasColunas = analise.sugestao.separador !== rascunho.separador
  const livre = outrasColunas || (perfilId === null && layoutIntocado(rascunho, anterior.sugestao))
  if (livre && (perfil || perfilFalhou)) return { ...relido, ...aplicarSugestao(analise, perfil, perfilFalhou) }

  return {
    ...relido,
    // As colunas de um perfil são todas escolhas, mesmo as iguais à sugestão.
    rascunho: refazerRascunho(rascunho, perfilId === null ? anterior.sugestao : null, analise.sugestao),
    avisoDoPerfil: undefined,
  }
}
