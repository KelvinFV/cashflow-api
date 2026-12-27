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

/** Traduz o ProblemDetail da API. O corpo pode nem ser dela (ex.: página de erro de um intermediário). */
export function erroDaResposta(status: number, corpo: unknown): ErroApi {
  const { detail, erros } = (corpo ?? {}) as { detail?: unknown; erros?: unknown }
  const padrao =
    status >= 500 ? 'O servidor está com problemas. Tente de novo em instantes.' : 'Não foi possível concluir a operação.'
  return new ErroApi(
    status,
    typeof detail === 'string' && detail ? detail : padrao,
    Array.isArray(erros) ? erros.filter(ehErroCampo) : [],
  )
}
