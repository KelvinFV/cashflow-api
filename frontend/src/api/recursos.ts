import { requisitar } from './cliente'
import type {
  AnaliseCsv,
  Autenticacao,
  CadastroRequest,
  Categoria,
  CategoriaRequest,
  Conta,
  ContaRequest,
  EdicaoTransacaoRequest,
  FiltroTransacoes,
  ImportacaoRequest,
  LeituraFixada,
  LoginRequest,
  NovaTransacaoRequest,
  Pagina,
  Perfil,
  PerfilRequest,
  PreviaDaImportacao,
  PreviaRequest,
  Reaplicacao,
  Regra,
  RegraRequest,
  ResultadoDaImportacao,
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

/** Folga para subir 1 MB em uma conexão ruim, além do minuto que o servidor pode levar para acordar. */
const LIMITE_DO_ENVIO_MS = 180_000

function formulario(arquivo: File, dados?: PreviaRequest | LeituraFixada): FormData {
  const partes = new FormData()
  partes.append('arquivo', arquivo)
  if (dados) partes.append('dados', new Blob([JSON.stringify(dados)], { type: 'application/json' }))
  return partes
}

export const importacoes = {
  /** Com `leitura`, refaz a análise respeitando o que a pessoa fixou. */
  analisar: (arquivo: File, leitura?: LeituraFixada, signal?: AbortSignal) =>
    requisitar<AnaliseCsv>('POST', '/api/importacoes/analise', {
      corpo: formulario(arquivo, leitura),
      soConsulta: true,
      limiteMs: LIMITE_DO_ENVIO_MS,
      signal,
    }),
  prever: (arquivo: File, dados: PreviaRequest, signal?: AbortSignal) =>
    requisitar<PreviaDaImportacao>('POST', '/api/importacoes/previa', {
      corpo: formulario(arquivo, dados),
      soConsulta: true,
      limiteMs: LIMITE_DO_ENVIO_MS,
      signal,
    }),
  gravar: (arquivo: File, dados: ImportacaoRequest) =>
    requisitar<ResultadoDaImportacao>('POST', '/api/importacoes', {
      corpo: formulario(arquivo, dados),
      limiteMs: LIMITE_DO_ENVIO_MS,
    }),
}

export const perfis = {
  listar: (signal?: AbortSignal) => requisitar<Perfil[]>('GET', '/api/importacoes/perfis', { signal }),
  buscar: (id: number, signal?: AbortSignal) => requisitar<Perfil>('GET', `/api/importacoes/perfis/${id}`, { signal }),
  criar: (corpo: PerfilRequest) => requisitar<Perfil>('POST', '/api/importacoes/perfis', { corpo }),
  alterar: (id: number, corpo: PerfilRequest) => requisitar<Perfil>('PUT', `/api/importacoes/perfis/${id}`, { corpo }),
  excluir: (id: number) => requisitar<void>('DELETE', `/api/importacoes/perfis/${id}`),
}
