import { apagarVisita } from './cliente'
import { iniciarSessao, sair, tokenDaVisita } from './sessao'
import type { Autenticacao } from './tipos'

/** Sai na hora. Se era uma visita, os dados dela são apagados em seguida. */
export function sairDoApp() {
  const visita = tokenDaVisita()
  sair()
  if (visita) apagarVisita(visita)
}

/** Depois de um login ou cadastro que deu certo. A visita que estava aberta não serve mais, e é apagada. */
export function entrarComCadastro(nova: Autenticacao) {
  const visita = tokenDaVisita()
  iniciarSessao(nova)
  if (visita) apagarVisita(visita)
}
