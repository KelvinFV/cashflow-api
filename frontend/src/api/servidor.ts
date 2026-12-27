/**
 * Sabe se o servidor parece estar dormindo. A hospedagem gratuita desliga a API quando ninguém usa, e a
 * próxima chamada espera ela subir ou recebe um erro da própria hospedagem.
 */
const ESPERA_MS = 3000
/** Se a API respondeu há menos tempo que isto, uma demora é só lentidão. */
const OCIOSA_MS = 5 * 60_000
/** Quanto a API costuma levar para subir. Vale para o aviso e para a repetição das consultas. */
export const TEMPO_PARA_ACORDAR_MS = 60_000

let ultimaResposta = -Infinity
let fimDoAviso: ReturnType<typeof setTimeout> | undefined
let acordando = false
const lentas = new Set<symbol>()
const ouvintes = new Set<() => void>()

function atualizar() {
  const valor = fimDoAviso !== undefined || lentas.size > 0
  if (acordando === valor) return
  acordando = valor
  ouvintes.forEach((avisar) => avisar())
}

function esquecerAvisos() {
  clearTimeout(fimDoAviso)
  fimDoAviso = undefined
  lentas.clear()
  atualizar()
}

export const servidor = {
  estaAcordando: () => acordando,

  assinar(ouvinte: () => void) {
    ouvintes.add(ouvinte)
    return () => {
      ouvintes.delete(ouvinte)
    }
  },

  /** Chame ao iniciar uma requisição; a função devolvida encerra a espera. */
  acompanhar(): () => void {
    const requisicao = Symbol()
    const relogio = setTimeout(() => {
      if (Date.now() - ultimaResposta < OCIOSA_MS) return
      lentas.add(requisicao)
      atualizar()
    }, ESPERA_MS)
    return () => {
      clearTimeout(relogio)
      lentas.delete(requisicao)
      atualizar()
    }
  },

  /** A API respondeu, mesmo que com erro: está acordada. */
  respondeu() {
    ultimaResposta = Date.now()
    esquecerAvisos()
  },

  /** Quem respondeu foi a hospedagem. O aviso fica até a API responder ou o tempo de subir passar. */
  naoAcordou() {
    ultimaResposta = -Infinity
    fimDoAviso ??= setTimeout(() => {
      fimDoAviso = undefined
      atualizar()
    }, TEMPO_PARA_ACORDAR_MS)
    atualizar()
  },

  /** Volta ao estado inicial. Só para os testes. */
  reiniciar() {
    ultimaResposta = -Infinity
    esquecerAvisos()
  },
}
