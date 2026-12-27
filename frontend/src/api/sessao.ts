import { queryClient } from './queryClient'
import type { Autenticacao } from './tipos'

const CHAVE = 'cashflow.sessao'

export interface EstadoDaSessao {
  sessao: Autenticacao | null
  /** Verdadeiro quando a API recusou o token, para o login explicar por que a pessoa voltou para lá. */
  expirou: boolean
}

let estado: EstadoDaSessao = { sessao: ler(), expirou: false }
const ouvintes = new Set<() => void>()

/** Avisa as outras abas de quem saiu. Leva só o id do usuário, nunca o token. */
const canal = new BroadcastChannel(CHAVE)
canal.onmessage = ({ data }: MessageEvent<unknown>) => {
  if (estado.sessao && estado.sessao.usuario.id === data) trocar({ sessao: null, expirou: false })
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

export function iniciarSessao(sessao: Autenticacao) {
  trocar({ sessao, expirou: false })
}

export function sair() {
  if (estado.sessao) canal.postMessage(estado.sessao.usuario.id)
  trocar({ sessao: null, expirou: false })
}

/** Ignora a recusa de um token antigo que chega depois de um novo login. */
export function expirarSessao(tokenRecusado: string | undefined) {
  if (estado.sessao && estado.sessao.token === tokenRecusado) trocar({ sessao: null, expirou: true })
}
