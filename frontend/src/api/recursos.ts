import { requisitar } from './cliente'
import { ErroApi, ServidorDormindo } from './erros'
import { servidor } from './servidor'
import type {
  AnaliseCsv,
  Autenticacao,
  CadastroRequest,
  Categoria,
  CategoriaRequest,
  Conta,
  ContaRequest,
  CopiaDeOrcamentos,
  EdicaoOrcamentoRequest,
  EdicaoTransacaoRequest,
  Evolucao,
  FiltroTransacoes,
  GastosPorCategoria,
  ImportacaoRequest,
  LeituraFixada,
  LoginRequest,
  MaioresEstabelecimentos,
  Meta,
  MetaRequest,
  NovaTransacaoRequest,
  NovoOrcamentoRequest,
  Orcamento,
  Pagina,
  Perfil,
  PerfilRequest,
  PreviaDaImportacao,
  PreviaRequest,
  Reaplicacao,
  Regra,
  RegraRequest,
  ResultadoDaImportacao,
  ResumoMensal,
  Transacao,
} from './tipos'

export const TAMANHO_DA_PAGINA = 20

/**
 * Espera a API responder, para o pedido seguinte já a encontrar de pé. Qualquer resposta dela serve, até um erro.
 * Como é um GET, o cliente pode repeti-lo sem risco.
 */
async function acordarServidor(signal?: AbortSignal) {
  try {
    await requisitar('GET', '/api/saude', { publica: true, signal })
  } catch (erro) {
    if (!(erro instanceof ErroApi) || erro.status === 0 || erro instanceof ServidorDormindo) throw erro
  }
}

/** Login e cadastro não se repetem, então o servidor precisa estar de pé antes. Se ele respondeu há pouco, está. */
async function enviarAcesso(caminho: string, corpo: LoginRequest | CadastroRequest) {
  if (!servidor.respondeuHaPouco()) await acordarServidor()
  return requisitar<Autenticacao>('POST', caminho, { corpo, publica: true })
}

export const auth = {
  entrar: (pedido: LoginRequest) => enviarAcesso('/api/auth/login', pedido),
  cadastrar: (pedido: CadastroRequest) => enviarAcesso('/api/auth/cadastro', pedido),
  /** Cada chamada cria um visitante. Por isso o POST sai uma vez só, e a espera pelo servidor vem antes dele. */
  async visitar(signal: AbortSignal) {
    await acordarServidor(signal)
    // Quem cancelou durante a espera não pode deixar um visitante criado.
    signal.throwIfAborted()
    return requisitar<Autenticacao>('POST', '/api/auth/visitante', { publica: true, signal })
  },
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
  /** Se o usuário tem alguma transação, de qualquer data. */
  existem: async (signal?: AbortSignal) => {
    const parametros = { pagina: 0, tamanho: 1 }
    return (await requisitar<Pagina<Transacao>>('GET', '/api/transacoes', { parametros, signal })).totalItens > 0
  },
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

export const orcamentos = {
  listar: (mes: string, signal?: AbortSignal) =>
    requisitar<Orcamento[]>('GET', '/api/orcamentos', { parametros: { mes }, signal }),
  criar: (corpo: NovoOrcamentoRequest) => requisitar<Orcamento>('POST', '/api/orcamentos', { corpo }),
  alterar: (id: number, corpo: EdicaoOrcamentoRequest) =>
    requisitar<Orcamento>('PUT', `/api/orcamentos/${id}`, { corpo }),
  excluir: (id: number) => requisitar<void>('DELETE', `/api/orcamentos/${id}`),
  /** Traz do mês anterior a `mes` só o que ainda falta nele. */
  copiar: (mes: string) => requisitar<CopiaDeOrcamentos>('POST', '/api/orcamentos/copiar', { corpo: { mes } }),
}

export const metas = {
  listar: (signal?: AbortSignal) => requisitar<Meta[]>('GET', '/api/metas', { signal }),
  buscar: (id: number) => requisitar<Meta>('GET', `/api/metas/${id}`),
  criar: (corpo: MetaRequest) => requisitar<Meta>('POST', '/api/metas', { corpo }),
  alterar: (id: number, corpo: MetaRequest) => requisitar<Meta>('PUT', `/api/metas/${id}`, { corpo }),
  /** O PUT substitui a meta inteira: o que não mudou aqui vem do gravado agora, que outra aba pode ter mudado. */
  async mudar(id: number, mudancas: Partial<MetaRequest>) {
    const { nome, valorAlvoCentavos, valorGuardadoCentavos, prazo } = await metas.buscar(id)
    return metas.alterar(id, { nome, valorAlvoCentavos, valorGuardadoCentavos, prazo, ...mudancas })
  },
  excluir: (id: number) => requisitar<void>('DELETE', `/api/metas/${id}`),
}

const QUANTOS_ESTABELECIMENTOS = 5

export const relatorios = {
  resumo: (mes: string, signal?: AbortSignal) =>
    requisitar<ResumoMensal>('GET', '/api/relatorios/resumo', { parametros: { mes }, signal }),
  gastosPorCategoria: (mes: string, signal?: AbortSignal) =>
    requisitar<GastosPorCategoria>('GET', '/api/relatorios/gastos-por-categoria', { parametros: { mes }, signal }),
  evolucao: (mes: string, signal?: AbortSignal) =>
    requisitar<Evolucao>('GET', '/api/relatorios/evolucao', { parametros: { mes }, signal }),
  maioresEstabelecimentos: (mes: string, signal?: AbortSignal) =>
    requisitar<MaioresEstabelecimentos>('GET', '/api/relatorios/maiores-estabelecimentos', {
      parametros: { mes, limite: QUANTOS_ESTABELECIMENTOS },
      signal,
    }),
}
