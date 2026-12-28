import { useRef } from 'react'
import type { MudancaDeLayout } from '../../utils/estadoDaImportacao'
import type { RascunhoDeLayout } from '../../utils/layoutCsv'
import { SeletorDeColuna } from './SeletorDeColuna'

interface Props {
  rascunho: RascunhoDeLayout
  colunas: string[]
  erros: Record<string, string>
  travado: boolean
  /** Fatura com os valores da amostra positivos: sem inverter, as compras entrariam como receita. */
  pareceInvertido: boolean
  onMudar: (mudanca: MudancaDeLayout) => void
}

/** Uma coluna de valor com sinal, ou uma para o que saiu e outra para o que entrou. */
export function CamposDoValor({ rascunho, colunas, erros, travado, pareceInvertido, onMudar }: Props) {
  const { duasColunas, colunaValor, colunaDebito, colunaCredito, inverterSinal } = rascunho
  const inverterRef = useRef<HTMLInputElement>(null)

  return (
    <>
      <fieldset className="tipo">
        <legend>Como o valor aparece no arquivo</legend>
        <label>
          <input
            type="radio"
            name="jeito-do-valor"
            disabled={travado}
            checked={!duasColunas}
            onChange={() => onMudar({ duasColunas: false })}
          />
          Em uma coluna
        </label>
        <label>
          <input
            type="radio"
            name="jeito-do-valor"
            disabled={travado}
            checked={duasColunas}
            onChange={() => onMudar({ duasColunas: true })}
          />
          Débito e crédito
        </label>
      </fieldset>
      {duasColunas ? (
        <div className="campos-lado-a-lado">
          <SeletorDeColuna
            campo="colunaDebito"
            valor={colunaDebito}
            colunas={colunas}
            travado={travado}
            erro={erros['layout.colunaDebito']}
            onMudar={(coluna) => onMudar({ colunaDebito: coluna })}
          />
          <SeletorDeColuna
            campo="colunaCredito"
            valor={colunaCredito}
            colunas={colunas}
            travado={travado}
            erro={erros['layout.colunaCredito']}
            onMudar={(coluna) => onMudar({ colunaCredito: coluna })}
          />
        </div>
      ) : (
        <>
          <SeletorDeColuna
            campo="colunaValor"
            valor={colunaValor}
            colunas={colunas}
            travado={travado}
            erro={erros['layout.colunaValor']}
            onMudar={(coluna) => onMudar({ colunaValor: coluna })}
          />
          <div>
            <label className="opcao">
              <input
                ref={inverterRef}
                type="checkbox"
                disabled={travado}
                checked={inverterSinal}
                aria-invalid={Boolean(erros['layout.inverterSinal'])}
                aria-describedby={erros['layout.inverterSinal'] ? 'erro-do-sinal' : undefined}
                onChange={(evento) => onMudar({ inverterSinal: evento.target.checked })}
              />
              <span>Inverter o sinal (faturas em que a compra aparece positiva)</span>
            </label>
            {erros['layout.inverterSinal'] && (
              <p id="erro-do-sinal" className="campo-erro">
                {erros['layout.inverterSinal']}
              </p>
            )}
          </div>
          <div role="status" className="aviso-do-sinal">
            {pareceInvertido && (
              <div className="mensagem mensagem-aviso falha">
                <p>
                  Esta conta é um cartão, e a maioria dos valores do começo do arquivo é positiva. Se eles são compras,
                  inverta o sinal para que entrem como despesa.
                </p>
                <button
                  type="button"
                  className="botao"
                  disabled={travado}
                  onClick={() => {
                    // O botão some depois do clique; o foco segue para a opção que ele ligou.
                    inverterRef.current?.focus()
                    onMudar({ inverterSinal: true })
                  }}
                >
                  Inverter o sinal
                </button>
              </div>
            )}
          </div>
        </>
      )}
    </>
  )
}
