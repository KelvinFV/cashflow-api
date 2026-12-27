import { useEffect, useRef, useState } from 'react'
import { separarErros, type ErrosDeFormulario } from '../utils/formularios'

/** Guarda os erros do formulário e leva o foco ao primeiro campo com problema. */
export function useErrosDeFormulario(camposDaTela: readonly string[]) {
  const [erros, setErros] = useState<ErrosDeFormulario>({ campos: {} })
  const formularioRef = useRef<HTMLFormElement>(null)

  useEffect(() => {
    formularioRef.current?.querySelector<HTMLElement>('[aria-invalid="true"]')?.focus()
  }, [erros])

  return {
    erros,
    formularioRef,
    /** Mostra os erros locais e diz se o envio pode continuar. */
    conferir(campos: Record<string, string>): boolean {
      setErros({ campos })
      return Object.keys(campos).length === 0
    },
    mostrarErroDaApi(erro: unknown) {
      setErros(separarErros(erro, camposDaTela))
    },
  }
}
