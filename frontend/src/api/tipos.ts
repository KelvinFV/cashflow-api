/** Espelho dos DTOs do backend. Datas de transação são texto yyyy-MM-dd e dinheiro é inteiro em centavos. */

export interface Usuario {
  id: number
  nome: string
  email: string
}

export interface Autenticacao {
  token: string
  expiraEm: string
  usuario: Usuario
}

export interface LoginRequest {
  email: string
  senha: string
}

export interface CadastroRequest extends LoginRequest {
  nome: string
}

export type TipoConta = 'CORRENTE' | 'CARTAO' | 'CARTEIRA'

export interface Conta {
  id: number
  nome: string
  tipo: TipoConta
  criadoEm: string
}

export interface ContaRequest {
  nome: string
  tipo: TipoConta
}

export interface Categoria {
  id: number
  nome: string
}

export interface CategoriaRequest {
  nome: string
}

export interface Regra {
  id: number
  texto: string
  prioridade: number
  categoria: Categoria
}

export interface RegraRequest {
  texto: string
  categoriaId: number | null
  prioridade: number | null
}

export interface Reaplicacao {
  analisadas: number
  alteradas: number
}

export interface Transacao {
  id: number
  data: string
  descricao: string
  /** Negativo é despesa, positivo é receita. */
  valorCentavos: number
  conta: { id: number; nome: string }
  /** Nula significa "Sem categoria". */
  categoria: Categoria | null
  categoriaManual: boolean
}

export interface NovaTransacaoRequest {
  contaId: number | null
  data: string
  descricao: string
  valorCentavos: number
  /** Nula deixa as regras escolherem. */
  categoriaId: number | null
}

/** Substitui os dois campos: categoriaId nulo grava "Sem categoria". */
export interface EdicaoTransacaoRequest {
  descricao: string
  categoriaId: number | null
}

export interface FiltroTransacoes {
  de?: string
  ate?: string
  contaId?: number
  categoriaId?: number
  semCategoria?: boolean
  texto?: string
}

export interface Pagina<T> {
  itens: T[]
  /** Começa em 0. */
  pagina: number
  tamanho: number
  totalItens: number
  totalPaginas: number
}

export type Separador = 'PONTO_E_VIRGULA' | 'VIRGULA'
export type Decimal = 'VIRGULA' | 'PONTO'

/** Como ler um CSV. Colunas começam em 0. Usa colunaValor ou o par débito e crédito, nunca os dois. */
export interface LayoutCsv {
  separador: Separador
  decimal: Decimal
  temCabecalho: boolean
  colunaData: number
  colunaDescricao: number
  colunaValor: number | null
  colunaDebito: number | null
  colunaCredito: number | null
  /** Só vale com colunaValor. */
  inverterSinal: boolean
}

/** Layout ainda sem as colunas que a análise não achou ou que a pessoa não escolheu. */
export type SugestaoDeLayout = Omit<LayoutCsv, 'colunaData' | 'colunaDescricao'> & {
  colunaData: number | null
  colunaDescricao: number | null
}

export interface AnaliseCsv {
  colunas: string[]
  amostra: string[][]
  sugestao: SugestaoDeLayout
  /** Perfil salvo com o mesmo cabeçalho do arquivo. */
  perfilId: number | null
  /** O que a pessoa precisa saber sobre o arquivo. Vazia se não houver nada. */
  avisos: string[]
}

/** O que a pessoa fixou para refazer a análise. Nulo deixa a API descobrir. */
export interface LeituraFixada {
  separador: Separador | null
  temCabecalho: boolean | null
}

export interface PreviaRequest {
  contaId: number
  layout: LayoutCsv
}

export interface ImportacaoRequest extends PreviaRequest {
  /** Linhas que não devem ser gravadas: as desmarcadas e as que a prévia mostrou como duplicadas. */
  ignorar: number[]
}

export type SituacaoDaLinha = 'NOVA' | 'DUPLICADA' | 'ERRO'

export interface LinhaDaPrevia {
  /** Linha do arquivo; a primeira é 1. */
  numero: number
  situacao: SituacaoDaLinha
  motivo: string | null
  /** Só em linhas novas suspeitas, como um saldo no meio das transações. */
  aviso: string | null
  data: string | null
  descricao: string | null
  valorCentavos: number | null
  categoria: Categoria | null
}

export interface PreviaDaImportacao {
  novas: number
  duplicadas: number
  erros: number
  linhas: LinhaDaPrevia[]
}

export interface ResultadoDaImportacao {
  gravadas: number
  duplicadas: number
  erros: number
  ignoradas: number
}

export interface PerfilRequest {
  nome: string
  layout: LayoutCsv
  /** Nomes das colunas, para reconhecer arquivos iguais. Nulo quando o layout não tem cabeçalho. */
  cabecalho: string[] | null
}

export interface Perfil extends PerfilRequest {
  id: number
}

export interface ErroCampo {
  campo: string
  mensagem: string
}
