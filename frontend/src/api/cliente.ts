import { ErroApi, erroDaResposta, ServidorDormindo, veioDaHospedagem } from './erros'
import { servidor, TEMPO_PARA_ACORDAR_MS } from './servidor'
import { estadoDaSessao, expirarSessao } from './sessao'

const BASE = (import.meta.env.VITE_API_URL || (import.meta.env.DEV ? 'http://localhost:8080' : '')).replace(/\/+$/, '')

/** Folga sobre o minuto que a hospedagem gratuita pode levar para acordar. */
const LIMITE_MS = 90_000
/** Pausa entre as tentativas de uma consulta enquanto o servidor acorda. */
const INTERVALO_MS = 5000

const GRAVACAO_INCERTA =
  'O servidor não confirmou a alteração, e ela pode ter sido gravada. Confira a lista antes de tentar de novo.'

type Metodo = 'GET' | 'POST' | 'PUT' | 'DELETE'
type Parametros = Record<string, string | number | boolean | undefined>

interface Opcoes {
  /** Vira JSON; um FormData (envio de arquivo) segue como está. */
  corpo?: unknown
  parametros?: Parametros
  signal?: AbortSignal
  /** Login e cadastro: não enviam o token, e um 401 é senha errada, não sessão vencida. */
  publica?: boolean
  /** Operação lenta por natureza: a demora dela não quer dizer que o servidor está dormindo. */
  demorada?: boolean
  /** POST que só consulta, como a prévia da importação: pode se repetir e nunca deixa gravação em dúvida. */
  soConsulta?: boolean
  /** Tempo máximo, para o que demora mais que uma chamada comum, como o envio de um arquivo. */
  limiteMs?: number
}

function soConsulta(metodo: Metodo, opcoes: Opcoes): boolean {
  return metodo === 'GET' || Boolean(opcoes.soConsulta)
}

/** Consultas se repetem enquanto o servidor acorda; gravações, nunca, porque poderiam gravar duas vezes. */
export async function requisitar<T>(metodo: Metodo, caminho: string, opcoes: Opcoes = {}): Promise<T> {
  const limite = AbortSignal.timeout(opcoes.limiteMs ?? LIMITE_MS)
  const desistirEm = Date.now() + TEMPO_PARA_ACORDAR_MS

  for (;;) {
    try {
      return await tentar<T>(metodo, caminho, opcoes, limite)
    } catch (erro) {
      const daTempo = Date.now() + INTERVALO_MS < desistirEm
      if (!soConsulta(metodo, opcoes) || !(erro instanceof ServidorDormindo) || !daTempo) throw erro
    }
    await new Promise((resolver) => setTimeout(resolver, INTERVALO_MS))
    opcoes.signal?.throwIfAborted()
  }
}

async function tentar<T>(metodo: Metodo, caminho: string, opcoes: Opcoes, limite: AbortSignal): Promise<T> {
  if (!BASE) throw new ErroApi(0, 'O endereço do servidor não foi configurado nesta versão do site.')

  const token = opcoes.publica ? undefined : estadoDaSessao().sessao?.token
  const cabecalhos: Record<string, string> = { Accept: 'application/json' }
  if (token) cabecalhos.Authorization = `Bearer ${token}`
  // Com FormData, é o navegador que define o Content-Type, porque só ele sabe o separador das partes.
  const formulario = opcoes.corpo instanceof FormData ? opcoes.corpo : undefined
  if (opcoes.corpo !== undefined && !formulario) cabecalhos['Content-Type'] = 'application/json'

  // Sem resposta clara, uma gravação pode ter acontecido. Login e cadastro não têm lista para conferir.
  const incerta = !soConsulta(metodo, opcoes) && !opcoes.publica
  const encerrarEspera = opcoes.demorada ? undefined : servidor.acompanhar()

  try {
    const resposta = await fetch(BASE + caminho + montarBusca(opcoes.parametros), {
      method: metodo,
      headers: cabecalhos,
      body: formulario ?? (opcoes.corpo === undefined ? undefined : JSON.stringify(opcoes.corpo)),
      signal: opcoes.signal ? AbortSignal.any([opcoes.signal, limite]) : limite,
      // A API nunca redireciona; seguir um redirecionamento levaria os dados para outro endereço.
      redirect: 'error',
    })
    const corpo = lerJson(await resposta.text())

    if (veioDaHospedagem(resposta.status, corpo)) {
      servidor.naoAcordou()
      throw new ServidorDormindo(
        resposta.status,
        incerta ? GRAVACAO_INCERTA : 'O servidor ainda está acordando. Tente de novo em instantes.',
      )
    }
    servidor.respondeu()

    if (!resposta.ok) {
      if (resposta.status === 401 && !opcoes.publica) expirarSessao(token)
      throw erroDaResposta(resposta.status, corpo)
    }
    if (resposta.status === 204) return undefined as T
    if (corpo === undefined) {
      throw new ErroApi(
        0,
        incerta ? GRAVACAO_INCERTA : 'O servidor enviou uma resposta inesperada. Tente de novo em instantes.',
      )
    }
    return corpo as T
  } catch (erro) {
    if (erro instanceof ErroApi || opcoes.signal?.aborted) throw erro
    if (incerta) throw new ErroApi(0, GRAVACAO_INCERTA)
    throw new ErroApi(
      0,
      limite.aborted
        ? 'O servidor demorou demais para responder. Tente de novo em instantes.'
        : 'Não foi possível falar com o servidor. Confira sua internet e tente de novo em instantes.',
    )
  } finally {
    encerrarEspera?.()
  }
}

function montarBusca(parametros: Parametros = {}): string {
  const busca = new URLSearchParams()
  for (const [nome, valor] of Object.entries(parametros)) {
    if (valor !== undefined && valor !== '') busca.set(nome, String(valor))
  }
  const texto = busca.toString()
  return texto && `?${texto}`
}

function lerJson(texto: string): unknown {
  try {
    return JSON.parse(texto)
  } catch {
    return undefined
  }
}
