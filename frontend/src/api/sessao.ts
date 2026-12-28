import { queryClient } from './queryClient'
import type { Autenticacao } from './tipos'

const CHAVE = 'cashflow.sessao'

export interface EstadoDaSessao {
  sessao: Autenticacao | null
  /** O que terminou quando a API recusou o token, para o login explicar por que a pessoa voltou para lá. */
  expirou: 'sessao' | 'visita' | null
}

let estado: EstadoDaSessao = { sessao: ler(), expirou: null }
const ouvintes = new Set<() => void>()

/** Avisa as outras abas de quem saiu. Leva só o id do usuário, nunca o token. */
const canal = new BroadcastChannel(CHAVE)
canal.onmessage = ({ data }: MessageEvent<unknown>) => {
  if (estado.sessao && estado.sessao.usuario.id === data) trocar({ sessao: null, expirou: null })
}

function ler(): Autenticacao | null {
  try {
    const salva = JSON.parse(sessionStorage.getItem(CHAVE) ?? 'null') as Autenticacao | null
    return typeof salva?.token === 'string' && typeof salva.usuario?.nome === 'string' ? salva : null
  } catch {
    return null
  }
}

function gravar(sessao: Autenticacao | null) {
  try {
    if (sessao) sessionStorage.setItem(CHAVE, JSON.stringify(sessao))
    else sessionStorage.removeItem(CHAVE)
  } catch {
    // Armazenamento bloqueado pelo navegador: a sessão vale até recarregar a página.
  }
}

/** Toda troca de sessão esvazia o cache, para um usuário nunca ver dados do outro. */
function trocar(novo: EstadoDaSessao) {
  estado = novo
  gravar(novo.sessao)
  ouvintes.forEach((avisar) => avisar())
  queryClient.clear()
}

export function estadoDaSessao(): EstadoDaSessao {
  return estado
}

export function assinarSessao(ouvinte: () => void) {
  ouvintes.add(ouvinte)
  return () => {
    ouvintes.delete(ouvinte)
  }
}

/** O token da visita aberta nesta aba. Nada se a sessão guardada já for outra: a visita pode estar em uso. */
export function tokenDaVisita(): string | undefined {
  const { sessao } = estado
  if (!sessao?.usuario.visitante) return undefined
  const guardada = ler()
  return guardada && guardada.token !== sessao.token ? undefined : sessao.token
}

export function iniciarSessao(sessao: Autenticacao) {
  trocar({ sessao, expirou: null })
}

export function sair() {
  if (estado.sessao) canal.postMessage(estado.sessao.usuario.id)
  trocar({ sessao: null, expirou: null })
}

/** Ignora a recusa de um token antigo que chega depois de um novo login. */
export function expirarSessao(tokenRecusado: string | undefined) {
  if (!estado.sessao || estado.sessao.token !== tokenRecusado) return
  trocar({ sessao: null, expirou: estado.sessao.usuario.visitante ? 'visita' : 'sessao' })
}
