import { limitar } from '../../utils/textos'
import { MAXIMO_DE_COLUNAS, NOMES_DAS_COLUNAS, type CampoDeColuna } from '../../utils/layoutCsv'
import { Campo } from '../Campo'

interface Props {
  campo: CampoDeColuna
  valor: number | null
  colunas: string[]
  erro?: string
  /** Enquanto o arquivo é relido, as colunas podem mudar. */
  travado: boolean
  onMudar: (coluna: number | null) => void
}

export function SeletorDeColuna({ campo, valor, colunas, erro, travado, onMudar }: Props) {
  return (
    <Campo rotulo={NOMES_DAS_COLUNAS[campo]} erro={erro}>
      {(atributos) => (
        <select
          {...atributos}
          disabled={travado}
          // Um perfil pode apontar para uma coluna que este arquivo não tem.
          value={valor !== null && valor < colunas.length ? valor : ''}
          onChange={(evento) => onMudar(evento.target.value ? Number(evento.target.value) : null)}
        >
          <option value="">Escolha a coluna</option>
          {colunas.slice(0, MAXIMO_DE_COLUNAS).map((nome, i) => (
            <option key={i} value={i}>
              {limitar(nome, 60)}
            </option>
          ))}
        </select>
      )}
    </Campo>
  )
}
