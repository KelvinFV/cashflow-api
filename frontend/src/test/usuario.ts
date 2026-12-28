import original from '@testing-library/user-event'

/**
 * O mesmo userEvent, sem a pausa entre uma tecla e outra. No Windows cada pausa leva cerca de 15 ms, e digitar um
 * e-mail e uma senha custava meio segundo. Os eventos e as verificações são os mesmos.
 */
const SEM_PAUSA = { delay: null }

const userEvent = {
  clear: original.clear,
  tab: original.tab,
  click: (elemento: Element) => original.click(elemento, SEM_PAUSA),
  dblClick: (elemento: Element) => original.dblClick(elemento, SEM_PAUSA),
  keyboard: (texto: string) => original.keyboard(texto, SEM_PAUSA),
  selectOptions: (campo: Element, opcoes: string | string[] | HTMLElement) => original.selectOptions(campo, opcoes, SEM_PAUSA),
  type: (campo: Element, texto: string) => original.type(campo, texto, SEM_PAUSA),
  upload: (campo: HTMLElement, arquivos: File | File[]) => original.upload(campo, arquivos, SEM_PAUSA),
}

export default userEvent
