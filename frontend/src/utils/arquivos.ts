import { ErroApi } from '../api/erros'

/** Mesmo limite da API: 1 MB. */
export const MAXIMO_DE_BYTES = 1024 * 1024

const VAZIO = 'Este arquivo está vazio. Baixe o extrato de novo e escolha o arquivo novo.'

/** Recusa sem enviar nada. Devolve a explicação, ou undefined se o arquivo serve. */
export function problemaNoArquivo(arquivo: Pick<File, 'size'>): string | undefined {
  if (arquivo.size === 0) return VAZIO
  if (arquivo.size > MAXIMO_DE_BYTES) {
    return 'Este arquivo tem mais de 1 MB, o máximo aceito. Baixe um período menor no site do banco.'
  }
  return undefined
}

/** No mesmo formato dos erros da API, para a tela tratar os dois do mesmo jeito. */
function erroNoArquivo(mensagem: string): ErroApi {
  return new ErroApi(400, mensagem, [{ campo: 'arquivo', mensagem }])
}

export async function lerArquivo(arquivo: File): Promise<Uint8Array<ArrayBuffer>> {
  try {
    return new Uint8Array(await arquivo.arrayBuffer())
  } catch {
    throw erroNoArquivo('Não foi possível ler este arquivo. Confira se ele ainda está no computador e escolha de novo.')
  }
}

/**
 * Devolve uma cópia na memória para enviar, depois de confirmar que o arquivo no disco ainda é o que a
 * pessoa conferiu. Só guardar a cópia importaria, sem aviso, uma versão antiga do arquivo.
 */
export async function copiaConferida(arquivo: File, conteudo: Uint8Array<ArrayBuffer>): Promise<File> {
  const atual = await arquivo.arrayBuffer().then(
    (dados) => new Uint8Array(dados),
    () => undefined,
  )
  if (atual?.length !== conteudo.length || !atual.every((byte, i) => byte === conteudo[i])) {
    throw erroNoArquivo('O arquivo foi alterado ou apagado do computador depois que você o escolheu. Escolha de novo.')
  }
  return copiar(arquivo, conteudo)
}

export function copiar(arquivo: File, conteudo: Uint8Array<ArrayBuffer>): File {
  return new File([conteudo], arquivo.name, { type: 'text/csv' })
}
