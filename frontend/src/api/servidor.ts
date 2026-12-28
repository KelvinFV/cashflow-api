/**
 * Sabe se o servidor parece estar dormindo. A hospedagem gratuita desliga a API quando ninguém usa, e a
 * próxima chamada espera ela subir ou recebe um erro da própria hospedagem.
 */
const ESPERA_MS = 3000
/** Se a API respondeu há menos tempo que isto, uma demora é só lentidão. */
const OCIOSA_MS = 5 * 60_000
/** Quanto a API costuma levar para subir. Vale para o aviso e para a repetição das consultas. */
export const TEMPO_PARA_ACORDAR_MS = 60_000

/** Em 'sem-resposta' não dá para saber se ele está acordando ou fora do ar. */
export type EstadoDoServidor = 'normal' | 'acordando' | 'sem-resposta'

let ultimaResposta = -Infinity
let fimDoAviso: ReturnType<typeof setTimeout> | undefined
let estado: EstadoDoServidor = 'normal'
const lentas = new Set<symbol>()
const semResposta = new Set<symbol>()
const ouvintes = new Set<() => void>()

function calcular(): EstadoDoServidor {
  // O erro da hospedagem prova que ele está acordando; a falta de resposta, não.
  if (fimDoAviso !== undefined) return 'acordando'
  if (semResposta.size > 0) return 'sem-resposta'
  return lentas.size > 0 ? 'acordando' : 'normal'
}

function atualizar() {
  const novo = calcular()
  if (estado === novo) return
  estado = novo
  ouvintes.forEach((avisar) => avisar())
}

function esquecerAvisos() {
  clearTimeout(fimDoAviso)
  fimDoAviso = undefined
  lentas.clear()
  semResposta.clear()
  atualizar()
}

export const servidor = {
  estado: () => estado,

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
      if (servidor.respondeuHaPouco()) return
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

  respondeuHaPouco: () => Date.now() - ultimaResposta < OCIOSA_MS,

  /** Uma chamada ficou sem resposta: não dá mais para supor que a API está acordada. */
  perdeuContato() {
    ultimaResposta = -Infinity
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

  /** A consulta falhou sem explicação e vai se repetir. O aviso fica até `pararDeRepetir` ou a API responder. */
  naoRespondeu(consulta: symbol) {
    semResposta.add(consulta)
    atualizar()
  },

  pararDeRepetir(consulta: symbol) {
    semResposta.delete(consulta)
    atualizar()
  },

  /** Volta ao estado inicial. Só para os testes. */
  reiniciar() {
    ultimaResposta = -Infinity
    esquecerAvisos()
  },
}
