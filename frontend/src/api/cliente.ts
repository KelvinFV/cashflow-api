import { ErroApi, erroDaResposta, podeEstarAcordando, SemResposta, ServidorDormindo, veioDaHospedagem } from './erros'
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
  /** Login, cadastro e visita: não enviam o token, e um 401 é senha errada, não sessão vencida. */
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
  const consulta = Symbol()

  try {
    for (;;) {
      try {
        return await tentar<T>(metodo, caminho, opcoes, limite)
      } catch (erro) {
        const daTempo = Date.now() + INTERVALO_MS < desistirEm
        if (!soConsulta(metodo, opcoes) || !podeEstarAcordando(erro) || !daTempo) throw erro
        if (erro instanceof SemResposta) servidor.naoRespondeu(consulta)
      }
      await pausar(INTERVALO_MS, opcoes.signal)
    }
  } finally {
    servidor.pararDeRepetir(consulta)
  }
}

/** Termina antes, com erro, se a consulta for cancelada. */
function pausar(ms: number, signal?: AbortSignal): Promise<void> {
  return new Promise((resolver, recusar) => {
    signal?.throwIfAborted()
    const cancelar = () => {
      clearTimeout(relogio)
      recusar(signal?.reason)
    }
    const relogio = setTimeout(() => {
      signal?.removeEventListener('abort', cancelar)
      resolver()
    }, ms)
    signal?.addEventListener('abort', cancelar, { once: true })
  })
}

async function tentar<T>(metodo: Metodo, caminho: string, opcoes: Opcoes, limite: AbortSignal): Promise<T> {
  if (!BASE) throw new ErroApi(0, 'O endereço do servidor não foi configurado nesta versão do site.')

  const token = opcoes.publica ? undefined : estadoDaSessao().sessao?.token
  const cabecalhos: Record<string, string> = { Accept: 'application/json' }
  if (token) cabecalhos.Authorization = `Bearer ${token}`
  // Com FormData, é o navegador que define o Content-Type, porque só ele sabe o separador das partes.
  const formulario = opcoes.corpo instanceof FormData ? opcoes.corpo : undefined
  if (opcoes.corpo !== undefined && !formulario) cabecalhos['Content-Type'] = 'application/json'

  // Sem resposta clara, uma gravação pode ter acontecido. Login, cadastro e visita não têm lista para conferir.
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
      throw erroDaResposta(resposta.status, corpo, resposta.headers.get('Retry-After'))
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
    servidor.perdeuContato()
    if (incerta) throw new ErroApi(0, GRAVACAO_INCERTA)
    if (limite.aborted) throw new ErroApi(0, 'O servidor demorou demais para responder. Tente de novo em instantes.')
    // Sem internet, esperar não adianta. Com ela, o servidor pode estar dormindo.
    const Falha = erro instanceof TypeError && soConsulta(metodo, opcoes) && navigator.onLine ? SemResposta : ErroApi
    throw new Falha(0, 'Não foi possível falar com o servidor. Confira sua internet e tente de novo em instantes.')
  } finally {
    encerrarEspera?.()
  }
}

/**
 * Apaga a visita que terminou. Ninguém espera o resultado: se falhar, a limpeza diária do servidor a apaga depois. Por
 * isso não passa por `requisitar`, que mostraria avisos. Com keepalive, o pedido segue mesmo se a página fechar.
 */
export function apagarVisita(token: string) {
  if (!BASE) return
  fetch(`${BASE}/api/auth/visitante`, {
    method: 'DELETE',
    headers: { Accept: 'application/json', Authorization: `Bearer ${token}` },
    keepalive: true,
    redirect: 'error',
  }).catch(() => {})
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
