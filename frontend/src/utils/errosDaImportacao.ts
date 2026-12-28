import { ErroApi, ServidorDormindo } from '../api/erros'
import { SEM_ARQUIVO, SEM_PREVIA, type EstadoDaImportacao } from './estadoDaImportacao'
import { separarErros, type ErrosDeFormulario } from './formularios'
import { colunasEmUso, type RascunhoDeLayout } from './layoutCsv'

export const CONTA_SUMIU = 'A conta escolhida não existe mais. Escolha outra.'

const CAMPOS_DO_ARQUIVO = ['arquivo', 'contaId']
export const CAMPOS_TECNICOS = ['layout.separador', 'layout.decimal', 'layout.temCabecalho']

/** Erros dos campos à vista no passo das colunas. Os de um campo escondido viram mensagem geral. */
export function separarErrosDoLayout(erro: unknown, rascunho: Pick<RascunhoDeLayout, 'duasColunas'>): ErrosDeFormulario {
  const colunas = colunasEmUso(rascunho).map((campo) => `layout.${campo}`)
  const sinal = rascunho.duasColunas ? [] : ['layout.inverterSinal']
  return separarErros(erro, [...CAMPOS_TECNICOS, ...colunas, ...sinal])
}

/** Leva cada erro da API ao passo em que a pessoa pode resolvê-lo. */
export function aplicarFalha(estado: EstadoDaImportacao, erro: unknown): EstadoDaImportacao {
  if (erro instanceof ErroApi && erro.status === 413 && erro.erros.length === 0) {
    const arquivo = 'Este arquivo é grande demais. O máximo é 1 MB.'
    return { ...estado, ...SEM_ARQUIVO, passo: 'arquivo', erros: { campos: { arquivo } } }
  }
  // A análise não envia a conta, então o 404 só fala dela nos passos seguintes.
  if (erro instanceof ErroApi && erro.status === 404 && estado.passo !== 'arquivo') return perderConta(estado)

  const doArquivo = separarErros(erro, CAMPOS_DO_ARQUIVO)
  if (Object.keys(doArquivo.campos).length > 0) {
    // Um arquivo recusado não serve para continuar; já a conta pode ser trocada sem escolher o arquivo de novo.
    const descartado = doArquivo.campos.arquivo ? SEM_ARQUIVO : SEM_PREVIA
    return { ...estado, ...descartado, passo: 'arquivo', erros: doArquivo }
  }
  if (estado.rascunho) {
    const doLayout = separarErrosDoLayout(erro, estado.rascunho)
    if (Object.keys(doLayout.campos).length > 0) return { ...estado, ...SEM_PREVIA, passo: 'colunas', erros: doLayout }
  }
  return { ...estado, erros: doArquivo }
}

export function perderConta(estado: EstadoDaImportacao): EstadoDaImportacao {
  return {
    ...estado,
    ...SEM_PREVIA,
    contaId: null,
    contaPerdida: true,
    passo: 'arquivo',
    erros: { campos: { contaId: CONTA_SUMIU } },
  }
}

/** Sem resposta clara, a gravação pode ter acontecido. */
export function gravacaoFicouIncerta(erro: unknown): boolean {
  return erro instanceof ErroApi && (erro.status === 0 || erro instanceof ServidorDormindo)
}
