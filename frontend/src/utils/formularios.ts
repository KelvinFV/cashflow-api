import { ErroApi, mensagemDoErro } from '../api/erros'

export interface ErrosDeFormulario {
  /** Mensagem de cada campo, para aparecer ao lado dele. */
  campos: Record<string, string>
  /** O que não pertence a nenhum campo da tela. */
  geral?: string
}

export function separarErros(erro: unknown, camposDaTela: readonly string[]): ErrosDeFormulario {
  if (!(erro instanceof ErroApi) || erro.erros.length === 0) return { campos: {}, geral: mensagemDoErro(erro) }

  const campos: Record<string, string> = {}
  const soltos: string[] = []
  for (const { campo, mensagem } of erro.erros) {
    if (camposDaTela.includes(campo)) campos[campo] = campos[campo] ? `${campos[campo]} ${mensagem}` : mensagem
    else soltos.push(mensagem)
  }
  return { campos, geral: soltos.length ? soltos.join(' ') : undefined }
}

/** Confere os campos vazios antes de enviar. A chave é o campo e o valor é [conteúdo, mensagem]. */
export function camposVazios(campos: Record<string, readonly [string, string]>): Record<string, string> {
  return Object.fromEntries(
    Object.entries(campos)
      .filter(([, [valor]]) => !valor.trim())
      .map(([campo, [, mensagem]]) => [campo, mensagem]),
  )
}
