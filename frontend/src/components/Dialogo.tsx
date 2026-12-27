import { useId, useLayoutEffect, useRef, type ReactNode } from 'react'
import { AvisoDoServidor } from './AvisoDoServidor'

interface Props {
  titulo: string
  /** Durante um envio, Esc não fecha. */
  ocupado?: boolean
  onFechar: () => void
  children: ReactNode
}

/** Diálogo modal nativo: o navegador prende o foco dentro dele e o devolve a quem abriu. */
export function Dialogo({ titulo, ocupado = false, onFechar, children }: Props) {
  const ref = useRef<HTMLDialogElement>(null)
  const idDoTitulo = useId()

  // No layout effect a limpeza roda com o elemento ainda na página; só assim close() devolve o foco.
  useLayoutEffect(() => {
    const dialogo = ref.current
    dialogo?.showModal()
    return () => {
      dialogo?.close()
      requestAnimationFrame(focarTituloSeOFocoSePerdeu)
    }
  }, [])

  return (
    <dialog
      ref={ref}
      className="dialogo"
      aria-labelledby={idDoTitulo}
      onCancel={(evento) => {
        evento.preventDefault()
        if (!ocupado) onFechar()
      }}
      // Alguns navegadores fecham à força no segundo Esc; a tela precisa acompanhar.
      onClose={() => {
        if (ref.current && !ref.current.open) onFechar()
      }}
    >
      {/* O diálogo cobre e desativa o resto da página, inclusive o aviso de lá. */}
      <AvisoDoServidor />
      <h2 id={idDoTitulo}>{titulo}</h2>
      {children}
    </dialog>
  )
}

/** Quem abriu o diálogo pode ter sumido (o botão de uma linha apagada, por exemplo). */
function focarTituloSeOFocoSePerdeu() {
  if (document.activeElement === document.body) document.getElementById('titulo-da-pagina')?.focus()
}
