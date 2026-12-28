import '@testing-library/jest-dom/vitest'
import { cleanup, configure } from '@testing-library/react'
import { afterEach, beforeEach } from 'vitest'
import { servidor } from '../api/servidor'
import { sair } from '../api/sessao'

// O jsdom ainda não implementa os diálogos modais. Como no navegador, abrir leva o foco para o primeiro
// controle e fechar o devolve a quem abriu.
const focoAnterior = new WeakMap<HTMLDialogElement, Element | null>()
HTMLDialogElement.prototype.showModal ??= function (this: HTMLDialogElement) {
  focoAnterior.set(this, document.activeElement)
  this.open = true
  this.querySelector<HTMLElement>('button, input, select')?.focus()
}
HTMLDialogElement.prototype.close ??= function (this: HTMLDialogElement) {
  this.open = false
  const anterior = focoAnterior.get(this)
  if (anterior instanceof HTMLElement) anterior.focus()
}

// O padrão de 1 s para o findBy e o waitFor é pouco com a máquina ocupada. Só um teste que falha espera tudo isso.
configure({ asyncUtilTimeout: 4000 })

beforeEach(() => {
  window.location.hash = ''
})

afterEach(() => {
  cleanup()
  sair()
  servidor.reiniciar()
})
