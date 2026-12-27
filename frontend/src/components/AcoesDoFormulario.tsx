interface Props {
  enviando: boolean
  confirmar: string
  cancelar?: string
  onCancelar: () => void
}

export function AcoesDoFormulario({ enviando, confirmar, cancelar = 'Cancelar', onCancelar }: Props) {
  return (
    <div className="dialogo-acoes">
      <button type="button" className="botao" disabled={enviando} onClick={onCancelar}>
        {cancelar}
      </button>
      <button type="submit" className="botao botao-primario" disabled={enviando}>
        {enviando ? 'Enviando…' : confirmar}
      </button>
    </div>
  )
}
