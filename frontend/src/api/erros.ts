import { quandoTentarDeNovo } from '../utils/espera'
import type { ErroCampo } from './tipos'

/** Erro com mensagem pronta para mostrar ao usuário. Status 0 é falha de comunicação. */
export class ErroApi extends Error {
  readonly status: number
  readonly erros: ErroCampo[]

  constructor(status: number, mensagem: string, erros: ErroCampo[] = []) {
    super(mensagem)
    this.name = 'ErroApi'
    this.status = status
    this.erros = erros
  }
}

/** 502 a 504 da hospedagem: a API não chegou a responder. */
export class ServidorDormindo extends ErroApi {}

/** O fetch falhou sem dizer por quê. A hospedagem pode ter respondido sem CORS, que o navegador trata como falta de rede. */
export class SemResposta extends ErroApi {}

/** Falhas que o cliente HTTP repete, nas consultas, por cerca de 1 minuto. */
export function podeEstarAcordando(erro: unknown): boolean {
  return erro instanceof ServidorDormindo || erro instanceof SemResposta
}

export function mensagemDoErro(erro: unknown): string {
  return erro instanceof ErroApi ? erro.message : 'Algo deu errado. Tente de novo.'
}

/** Falhas passageiras: sem comunicação ou servidor com problema. */
export function podeSerPassageiro(erro: unknown): boolean {
  return erro instanceof ErroApi && (erro.status === 0 || erro.status >= 500)
}

function ehErroCampo(valor: unknown): valor is ErroCampo {
  const erro = valor as Partial<ErroCampo> | null
  return typeof erro?.campo === 'string' && typeof erro.mensagem === 'string'
}

/** A API também usa 503, mas sempre com um ProblemDetail; sem ele, quem respondeu foi a hospedagem. */
export function veioDaHospedagem(status: number, corpo: unknown): boolean {
  const { detail } = (corpo ?? {}) as { detail?: unknown }
  return status >= 502 && status <= 504 && typeof detail !== 'string'
}

function mensagemPadrao(status: number): string {
  if (status === 429) return 'Foram muitas tentativas seguidas. Espere um pouco antes de tentar de novo.'
  return status >= 500
    ? 'O servidor está com problemas. Tente de novo em instantes.'
    : 'Não foi possível concluir a operação.'
}

/** Traduz o ProblemDetail da API. O corpo pode nem ser dela (ex.: página de erro de um intermediário). */
export function erroDaResposta(status: number, corpo: unknown, retryAfter: string | null = null): ErroApi {
  const { detail, erros } = (corpo ?? {}) as { detail?: unknown; erros?: unknown }
  const mensagem = typeof detail === 'string' && detail ? detail : mensagemPadrao(status)
  return new ErroApi(
    status,
    status === 429 ? quandoTentarDeNovo(mensagem, retryAfter) : mensagem,
    Array.isArray(erros) ? erros.filter(ehErroCampo) : [],
  )
}
