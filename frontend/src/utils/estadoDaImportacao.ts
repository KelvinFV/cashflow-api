import type { AnaliseCsv, LeituraFixada, Perfil, PreviaDaImportacao, ResultadoDaImportacao } from '../api/tipos'
import type { ErrosDeFormulario } from './formularios'
import type { RascunhoDeLayout } from './layoutCsv'

export type Passo = 'arquivo' | 'colunas' | 'previa' | 'resultado'

export interface AvisoDoPerfil {
  tom: 'sucesso' | 'aviso'
  texto: string
}

export interface EstadoDaImportacao {
  passo: Passo
  contaId: number | null
  /** A conta escolhida deixou de existir. Só a pessoa escolhe a próxima, para o extrato não ir para a errada. */
  contaPerdida: boolean
  arquivo: File | null
  /** O que foi analisado; os envios seguintes conferem se o disco ainda tem isto. */
  conteudo: Uint8Array<ArrayBuffer> | null
  analise: AnaliseCsv | null
  /** A primeira análise, sem nada fixado: é a sugestão a que a pessoa pode voltar. */
  analiseInicial: AnaliseCsv | null
  /** O que estava fixado na análise atual. */
  leitura: LeituraFixada | null
  rascunho: RascunhoDeLayout | null
  perfilId: number | null
  /** Explicação sobre o perfil aplicado ou salvo. */
  avisoDoPerfil?: AvisoDoPerfil
  previa: PreviaDaImportacao | null
  /** A gravação ficou sem resposta: a prévia pode não valer mais e precisa ser refeita. */
  incerta: boolean
  /** Linhas novas desmarcadas, pela pessoa ou por terem aviso. */
  ignoradas: ReadonlySet<number>
  resultado: { numeros: ResultadoDaImportacao; diferenca?: string } | null
  erros: ErrosDeFormulario
}

/** O perfil salvo que a análise reconheceu, se deu para buscá-lo. */
export interface PerfilSugerido {
  perfil: Perfil | null
  perfilFalhou: boolean
}

export type AcaoDaImportacao =
  | { tipo: 'escolherConta'; contaId: number | null }
  | { tipo: 'contaSumiu' }
  | { tipo: 'escolherArquivo'; arquivo: File }
  | { tipo: 'recusarArquivo'; mensagem: string }
  | ({ tipo: 'analisado'; conteudo: Uint8Array<ArrayBuffer>; analise: AnaliseCsv } & PerfilSugerido)
  /** `escolhido`: a releitura foi pedida para aplicar um perfil. */
  | ({ tipo: 'relido'; analise: AnaliseCsv; leitura: LeituraFixada; escolhido: boolean } & PerfilSugerido)
  | { tipo: 'mudarLayout'; mudanca: MudancaDeLayout }
  | { tipo: 'aplicarPerfil'; perfil: Perfil }
  | { tipo: 'voltarASugestao' }
  | { tipo: 'perfilSalvo'; perfil: Perfil }
  | { tipo: 'perfilApagado' }
  | { tipo: 'mostrarErros'; campos: Record<string, string> }
  | { tipo: 'falhou'; erro: unknown }
  | { tipo: 'irPara'; passo: Passo }
  | { tipo: 'previaPronta'; contaId: number; previa: PreviaDaImportacao }
  | { tipo: 'marcar'; numero: number; gravar: boolean }
  | { tipo: 'marcarTodas'; gravar: boolean }
  | { tipo: 'gravacaoIncerta' }
  | { tipo: 'gravado'; numeros: ResultadoDaImportacao }
  | { tipo: 'recomecar' }

/** O separador e o cabeçalho ficam de fora: mudá-los exige que a API releia o arquivo. */
export type MudancaDeLayout = Partial<Omit<RascunhoDeLayout, 'separador' | 'temCabecalho'>>

export const SEM_ERROS: ErrosDeFormulario = { campos: {} }
export const SEM_PREVIA = { previa: null, incerta: false, ignoradas: new Set<number>() }
export const SEM_ARQUIVO = {
  arquivo: null,
  conteudo: null,
  analise: null,
  analiseInicial: null,
  leitura: null,
  rascunho: null,
  perfilId: null,
  avisoDoPerfil: undefined,
  ...SEM_PREVIA,
}

export const INICIAL: EstadoDaImportacao = {
  passo: 'arquivo',
  contaId: null,
  contaPerdida: false,
  resultado: null,
  erros: SEM_ERROS,
  ...SEM_ARQUIVO,
}
