import { Link } from 'react-router'
import type { ResultadoDaImportacao } from '../../api/tipos'
import { contar, formatarNumero } from '../../utils/textos'
import { TituloDoPasso } from './TituloDoPasso'

interface Props {
  numeros: ResultadoDaImportacao
  /** Por que o total gravado não é o que a prévia mostrou. */
  diferenca?: string
  onRecomecar: () => void
}

export function PassoResultado({ numeros, diferenca, onRecomecar }: Props) {
  const { gravadas, duplicadas, erros, ignoradas } = numeros
  const titulo =
    gravadas === 0 ? 'Nenhuma transação importada' : contar(gravadas, 'transação importada', 'transações importadas')
  return (
    <>
      <TituloDoPasso titulo={titulo} />
      {diferenca && <p className="mensagem mensagem-aviso">{diferenca}</p>}
      <ul className="lista resultado-numeros">
        <Numero nome="Duplicadas, que já estavam no CashFlow" valor={duplicadas} />
        <Numero nome="Com erro, que não deu para ler" valor={erros} />
        <Numero nome="Desmarcadas por você" valor={ignoradas} />
      </ul>
      <div className="passo-acoes">
        <button type="button" className="botao" onClick={onRecomecar}>
          Importar outro arquivo
        </button>
        <Link className="botao botao-primario" to="/transacoes">
          Ver transações
        </Link>
      </div>
    </>
  )
}

function Numero({ nome, valor }: { nome: string; valor: number }) {
  return (
    <li>
      <span className="lista-texto">{nome}</span>
      <strong>{formatarNumero(valor)}</strong>
    </li>
  )
}
