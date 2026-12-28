import { useMutation } from '@tanstack/react-query'
import { useCallback, useEffect, useRef } from 'react'

interface Opcoes<Pedido, Resultado> {
  enviar: (pedido: Pedido, signal: AbortSignal) => Promise<Resultado>
  aoConcluir: (resultado: Resultado) => void
  /** Dispensável para quem mostra o `erro` devolvido, que fica até o próximo envio ou cancelamento. */
  aoFalhar?: (erro: unknown) => void
}

/** Para consultas por POST: um envio novo cancela o anterior, e a resposta atrasada dele é ignorada. */
export function useEnvioMaisRecente<Pedido, Resultado>({ enviar, aoConcluir, aoFalhar }: Opcoes<Pedido, Resultado>) {
  const atual = useRef<AbortController>(undefined)
  const mutacao = useMutation({
    mutationFn: ({ pedido, signal }: { pedido: Pedido; signal: AbortSignal }) => enviar(pedido, signal),
  })

  const { reset } = mutacao

  useEffect(() => () => atual.current?.abort(), [])

  const cancelar = useCallback(() => {
    atual.current?.abort()
    reset()
  }, [reset])

  return {
    enviando: mutacao.isPending,
    /** O envio em andamento ou o que falhou. */
    pedido: mutacao.variables?.pedido,
    erro: mutacao.error,
    cancelar,
    executar(pedido: Pedido) {
      atual.current?.abort()
      const controle = new AbortController()
      atual.current = controle
      const { signal } = controle
      mutacao.mutate(
        { pedido, signal },
        {
          onSuccess: (resultado) => {
            if (!signal.aborted) aoConcluir(resultado)
          },
          onError: (erro) => {
            if (!signal.aborted) aoFalhar?.(erro)
          },
        },
      )
    },
  }
}
