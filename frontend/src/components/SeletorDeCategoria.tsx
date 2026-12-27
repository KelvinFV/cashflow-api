import type { ComponentProps } from 'react'
import type { Categoria } from '../api/tipos'

interface Props extends Omit<ComponentProps<'select'>, 'value' | 'onChange'> {
  opcoes: Categoria[]
  valor: number | null
  onMudar: (categoriaId: number | null) => void
  /** Texto da opção sem categoria: o significado muda de tela para tela. */
  opcaoVazia: string
}

export function SeletorDeCategoria({ opcoes, valor, onMudar, opcaoVazia, ...atributos }: Props) {
  return (
    <select
      {...atributos}
      value={valor ?? ''}
      onChange={(evento) => onMudar(evento.target.value ? Number(evento.target.value) : null)}
    >
      <option value="">{opcaoVazia}</option>
      {opcoes.map(({ id, nome }) => (
        <option key={id} value={id}>
          {nome}
        </option>
      ))}
    </select>
  )
}
