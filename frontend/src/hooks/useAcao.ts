import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useRef } from 'react'
import { ErroApi, podeSerPassageiro } from '../api/erros'
import { comCalculados, type Recurso } from './consultas'

/** Com o servidor lento, o diálogo fecha mesmo assim e a lista se atualiza depois. */
const ESPERA_DA_LISTA_MS = 3000

interface Opcoes<Pedido, Resultado> {
  enviar: (pedido: Pedido) => Promise<Resultado>
  /** Consultas que mudam com a ação. Orçamentos e relatórios entram sozinhos quando dependem delas. */
  invalida?: readonly Recurso[]
  /** Consultas que alimentam o formulário. Um 404 ou 409 indica que elas mudaram em outra aba. */
  confereNaFalha?: readonly Recurso[]
  aoConcluir?: (resultado: Resultado) => void
  aoFalhar?: (erro: unknown) => void
}

/** Mutação que atualiza as consultas afetadas e ignora um segundo envio enquanto o primeiro não termina. */
export function useAcao<Pedido = void, Resultado = void>(opcoes: Opcoes<Pedido, Resultado>) {
  const cliente = useQueryClient()
  // isPending só muda na próxima renderização; a ref barra um clique duplo antes disso.
  const ocupado = useRef(false)

  const atualizar = (recursos: readonly Recurso[] = []) =>
    Promise.all(comCalculados(recursos).map((recurso) => cliente.invalidateQueries({ queryKey: [recurso] })))

  const mutacao = useMutation({
    mutationFn: opcoes.enviar,
    // Espera a lista nova chegar: quando o diálogo fecha, a tela em geral já está certa.
    onSuccess: () =>
      Promise.race([
        atualizar(opcoes.invalida),
        new Promise((resolver) => setTimeout(resolver, ESPERA_DA_LISTA_MS)),
      ]),
    onError: (erro) => {
      // Sem resposta clara, a gravação pode ter acontecido: a lista precisa mostrar o que vale.
      if (podeSerPassageiro(erro)) void atualizar(opcoes.invalida)
      // A tela estava desatualizada: algum registro sumiu ou mudou em outro lugar.
      if (erro instanceof ErroApi && (erro.status === 404 || erro.status === 409)) {
        void atualizar([...(opcoes.invalida ?? []), ...(opcoes.confereNaFalha ?? [])])
      }
    },
  })

  return {
    enviando: mutacao.isPending,
    erro: mutacao.error,
    limparErro() {
      // Durante um envio não há erro na tela, e reset() perderia o resultado dele.
      if (!ocupado.current) mutacao.reset()
    },
    executar(pedido: Pedido) {
      if (ocupado.current) return
      ocupado.current = true
      mutacao.mutate(pedido, {
        onSuccess: (resultado) => opcoes.aoConcluir?.(resultado),
        onError: (erro) => opcoes.aoFalhar?.(erro),
        onSettled: () => {
          ocupado.current = false
        },
      })
    },
  }
}
