import { requisitar } from './cliente'
import type {
  Autenticacao,
  CadastroRequest,
  Categoria,
  CategoriaRequest,
  Conta,
  ContaRequest,
  EdicaoTransacaoRequest,
  FiltroTransacoes,
  LoginRequest,
  NovaTransacaoRequest,
  Pagina,
  Reaplicacao,
  Regra,
  RegraRequest,
  Transacao,
} from './tipos'

export const TAMANHO_DA_PAGINA = 20

export const auth = {
  entrar: (pedido: LoginRequest) =>
    requisitar<Autenticacao>('POST', '/api/auth/login', { corpo: pedido, publica: true }),
  cadastrar: (pedido: CadastroRequest) =>
    requisitar<Autenticacao>('POST', '/api/auth/cadastro', { corpo: pedido, publica: true }),
}

export const contas = {
  listar: (signal?: AbortSignal) => requisitar<Conta[]>('GET', '/api/contas', { signal }),
  criar: (corpo: ContaRequest) => requisitar<Conta>('POST', '/api/contas', { corpo }),
  alterar: (id: number, corpo: ContaRequest) => requisitar<Conta>('PUT', `/api/contas/${id}`, { corpo }),
  excluir: (id: number) => requisitar<void>('DELETE', `/api/contas/${id}`),
}

export const categorias = {
  listar: (signal?: AbortSignal) => requisitar<Categoria[]>('GET', '/api/categorias', { signal }),
  criar: (corpo: CategoriaRequest) => requisitar<Categoria>('POST', '/api/categorias', { corpo }),
  alterar: (id: number, corpo: CategoriaRequest) => requisitar<Categoria>('PUT', `/api/categorias/${id}`, { corpo }),
  excluir: (id: number) => requisitar<void>('DELETE', `/api/categorias/${id}`),
}

export const regras = {
  listar: (signal?: AbortSignal) => requisitar<Regra[]>('GET', '/api/regras', { signal }),
  criar: (corpo: RegraRequest) => requisitar<Regra>('POST', '/api/regras', { corpo }),
  alterar: (id: number, corpo: RegraRequest) => requisitar<Regra>('PUT', `/api/regras/${id}`, { corpo }),
  excluir: (id: number) => requisitar<void>('DELETE', `/api/regras/${id}`),
  reaplicar: () => requisitar<Reaplicacao>('POST', '/api/regras/reaplicar', { demorada: true }),
}

export const transacoes = {
  listar: (filtro: FiltroTransacoes, pagina: number, signal?: AbortSignal) =>
    requisitar<Pagina<Transacao>>('GET', '/api/transacoes', {
      parametros: { ...filtro, pagina, tamanho: TAMANHO_DA_PAGINA },
      signal,
    }),
  buscar: (id: number) => requisitar<Transacao>('GET', `/api/transacoes/${id}`),
  criar: (corpo: NovaTransacaoRequest) => requisitar<Transacao>('POST', '/api/transacoes', { corpo }),
  alterar: (id: number, corpo: EdicaoTransacaoRequest) =>
    requisitar<Transacao>('PUT', `/api/transacoes/${id}`, { corpo }),
  excluir: (id: number) => requisitar<void>('DELETE', `/api/transacoes/${id}`),
}
