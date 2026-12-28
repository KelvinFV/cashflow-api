import { useLayoutEffect, useRef, useState, type FormEvent } from 'react'
import { useOutletContext } from 'react-router'
import { auth } from '../api/recursos'
import { estadoDaSessao, iniciarSessao } from '../api/sessao'
import type { Autenticacao } from '../api/tipos'
import { entrarComCadastro } from '../api/visita'
import { useAcao } from './useAcao'
import { useEnvioMaisRecente } from './useEnvioMaisRecente'

type Entrada = 'visita' | 'formulario'
type Liberar = () => void

export interface Acesso {
  emAndamento: Entrada | null
  /** Reserva a vez e devolve como liberá-la, ou nada se outra entrada está em andamento. */
  reservar: (entrada: Entrada) => Liberar | undefined
  visita: { erro: Error | null; executar: () => void; cancelar: () => void }
}

/**
 * Uma entrada por vez: a visita, o login e o cadastro trocam a sessão, e dois ao mesmo tempo deixariam o acaso
 * escolher. Fica na rota que envolve as duas telas de acesso: ir de Entrar para Criar cadastro não perde a visita que
 * está sendo criada nem começa outra. Sair das duas cancela a visita.
 */
export function useControleDeAcesso(): Acesso {
  const [emAndamento, setEmAndamento] = useState<Entrada | null>(null)
  // O estado só muda na próxima renderização; a ref barra dois cliques no mesmo instante.
  const vez = useRef<symbol>(undefined)
  const liberarVisita = useRef<Liberar>(undefined)

  function reservar(entrada: Entrada): Liberar | undefined {
    if (vez.current) return undefined
    const minha = Symbol()
    vez.current = minha
    setEmAndamento(entrada)
    return () => {
      if (vez.current !== minha) return
      vez.current = undefined
      setEmAndamento(null)
    }
  }

  const envio = useEnvioMaisRecente<void, Autenticacao>({
    enviar: (_, signal) => auth.visitar(signal),
    aoConcluir: iniciarSessao,
    aoFalhar: () => liberarVisita.current?.(),
  })

  return {
    emAndamento,
    reservar,
    visita: {
      erro: envio.erro,
      executar() {
        const liberar = reservar('visita')
        if (!liberar) return
        liberarVisita.current = liberar
        envio.executar()
      },
      cancelar() {
        envio.cancelar()
        liberarVisita.current?.()
      },
    },
  }
}

export function useAcesso(): Acesso {
  return useOutletContext<Acesso>()
}

interface Opcoes<Pedido> {
  enviar: (pedido: Pedido) => Promise<Autenticacao>
  aoFalhar: (erro: unknown) => void
}

/** Login e cadastro. */
export function useEntradaPorFormulario<Pedido>({ enviar, aoFalhar }: Opcoes<Pedido>) {
  const { emAndamento, reservar } = useAcesso()
  const naTela = useRef(false)

  // No layout effect, a saída vale no mesmo instante em que a tela muda.
  useLayoutEffect(() => {
    naTela.current = true
    return () => {
      naTela.current = false
    }
  }, [])

  const acao = useAcao({
    async enviar({ pedido, liberar }: { pedido: Pedido; liberar: Liberar }) {
      const antes = estadoDaSessao().sessao
      try {
        const nova = await enviar(pedido)
        // Os links esperam a resposta, mas o voltar do navegador não. A pessoa pediu para entrar, e a resposta ainda
        // vale, a não ser que a sessão tenha mudado depois.
        if (naTela.current || estadoDaSessao().sessao === antes) entrarComCadastro(nova)
      } finally {
        liberar()
      }
    },
    aoFalhar,
  })

  return {
    /** Se outra entrada está em andamento. O foco vai para o botão, que leva a explicação junto. */
    bloqueado({ currentTarget }: FormEvent<HTMLFormElement>): boolean {
      if (emAndamento) currentTarget.querySelector<HTMLElement>('[type="submit"]')?.focus()
      return emAndamento !== null
    },
    executar(pedido: Pedido) {
      const liberar = reservar('formulario')
      if (liberar) acao.executar({ pedido, liberar })
    },
  }
}
