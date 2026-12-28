import { Campo } from './Campo'

interface Props {
  rotulo: string
  valor: string
  erro?: string
  dica?: string
  onMudar: (valor: string) => void
}

/** Valor em reais digitado como texto. O que já está nele fica selecionado ao entrar, para digitar por cima. */
export function CampoDeValor({ rotulo, valor, erro, dica, onMudar }: Props) {
  return (
    <Campo rotulo={rotulo} erro={erro} dica={dica}>
      {(atributos) => (
        <input
          {...atributos}
          className="campo-valor"
          inputMode="decimal"
          autoComplete="off"
          placeholder="0,00"
          value={valor}
          onFocus={(evento) => evento.target.select()}
          onChange={(evento) => onMudar(evento.target.value)}
        />
      )}
    </Campo>
  )
}
