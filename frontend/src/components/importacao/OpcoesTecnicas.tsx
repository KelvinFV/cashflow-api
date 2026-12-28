import { useState } from 'react'
import type { Decimal, LeituraFixada, Separador } from '../../api/tipos'
import { CAMPOS_TECNICOS } from '../../utils/errosDaImportacao'
import type { RascunhoDeLayout } from '../../utils/layoutCsv'
import { Campo } from '../Campo'

interface Props {
  rascunho: RascunhoDeLayout
  erros: Record<string, string>
  /** O arquivo inteiro caiu em uma coluna: quase sempre é o separador errado. */
  umaColunaSo: boolean
  /** A leitura pedida e ainda sem resposta: os controles já mostram a escolha nova. */
  relendo?: LeituraFixada
  onMudarSeparador: (separador: Separador) => void
  onMudarCabecalho: (temCabecalho: boolean) => void
  onMudarDecimal: (decimal: Decimal) => void
}

export function OpcoesTecnicas(props: Props) {
  const { rascunho, erros, umaColunaSo, relendo, onMudarSeparador, onMudarCabecalho, onMudarDecimal } = props
  const [aberto, setAberto] = useState(umaColunaSo)
  const comErro = CAMPOS_TECNICOS.some((campo) => erros[campo])

  return (
    <details
      className="opcoes-tecnicas"
      open={aberto || comErro}
      onToggle={(evento) => setAberto(evento.currentTarget.open)}
    >
      <summary>Mais opções</summary>
      <div className="opcoes-tecnicas-campos">
        <Campo
          rotulo="O que separa as colunas"
          dica={umaColunaSo ? 'Assim o arquivo tem uma coluna só. Tente a outra opção.' : 'Mude se as colunas acima parecem misturadas.'}
          erro={erros['layout.separador']}
        >
          {(atributos) => (
            <select
              {...atributos}
              value={relendo?.separador ?? rascunho.separador}
              onChange={(evento) => onMudarSeparador(evento.target.value as Separador)}
            >
              <option value="PONTO_E_VIRGULA">Ponto e vírgula ( ; )</option>
              <option value="VIRGULA">Vírgula ( , )</option>
            </select>
          )}
        </Campo>
        <Campo rotulo="Como os centavos aparecem" erro={erros['layout.decimal']}>
          {(atributos) => (
            <select
              {...atributos}
              disabled={Boolean(relendo)}
              value={rascunho.decimal}
              onChange={(evento) => onMudarDecimal(evento.target.value as Decimal)}
            >
              <option value="VIRGULA">Com vírgula: 1.234,56</option>
              <option value="PONTO">Com ponto: 1,234.56</option>
            </select>
          )}
        </Campo>
        <div>
          <label className="opcao">
            <input
              type="checkbox"
              checked={relendo?.temCabecalho ?? rascunho.temCabecalho}
              aria-invalid={Boolean(erros['layout.temCabecalho'])}
              aria-describedby={erros['layout.temCabecalho'] ? 'erro-do-cabecalho' : undefined}
              onChange={(evento) => onMudarCabecalho(evento.target.checked)}
            />
            <span>
              A primeira linha tem os nomes das colunas
              <small>Desmarque se ela já for uma transação. Linhas de título antes dos nomes são puladas.</small>
            </span>
          </label>
          {erros['layout.temCabecalho'] && (
            <p id="erro-do-cabecalho" className="campo-erro">
              {erros['layout.temCabecalho']}
            </p>
          )}
        </div>
      </div>
    </details>
  )
}
