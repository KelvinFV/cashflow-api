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

export interface ErroCampo {
  campo: string
  mensagem: string
}
