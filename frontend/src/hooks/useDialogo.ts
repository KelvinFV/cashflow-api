import { useState } from 'react'

/** Qual diálogo está aberto na página e a mensagem que o último deixou ao concluir. */
export function useDialogo<T>() {
  const [aberto, setAberto] = useState<T | null>(null)
  const [mensagem, setMensagem] = useState<string>()

  return {
    aberto,
    mensagem,
    abrir(dialogo: T) {
      setMensagem(undefined)
      setAberto(dialogo)
    },
    fechar() {
      setAberto(null)
    },
    /** Só mostra a mensagem, sem mexer no diálogo aberto. */
    avisar: setMensagem,
    concluir(texto: string) {
      setMensagem(texto)
      setAberto(null)
    },
  }
}
