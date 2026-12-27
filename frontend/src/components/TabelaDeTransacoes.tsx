import type { Transacao } from '../api/tipos'
import { formatarData } from '../utils/datas'
import { formatarComSinal } from '../utils/dinheiro'

interface Props {
  transacoes: Transacao[]
  /** Dados da consulta anterior, enquanto a nova não chega. */
  desatualizada: boolean
  podeEditar: boolean
  onEditar: (transacao: Transacao) => void
  onApagar: (transacao: Transacao) => void
}

/**
 * No celular o CSS transforma a tabela em lista. Trocar o display faria alguns navegadores deixarem de
 * anunciá-la como tabela, por isso os papéis estão escritos.
 */
export function TabelaDeTransacoes({ transacoes, desatualizada, podeEditar, onEditar, onApagar }: Props) {
  return (
    <table role="table" className="tabela" aria-label="Transações" aria-busy={desatualizada}>
      <thead role="rowgroup">
        <tr role="row">
          <th role="columnheader">Data</th>
          <th role="columnheader">Descrição</th>
          <th role="columnheader">Conta</th>
          <th role="columnheader">Categoria</th>
          <th role="columnheader" className="tabela-acoes">
            <span className="so-leitor">Ações</span>
          </th>
          <th role="columnheader" className="tabela-valor">
            Valor
          </th>
        </tr>
      </thead>
      <tbody role="rowgroup">
        {transacoes.map((transacao) => (
          <tr role="row" key={transacao.id}>
            <td role="cell" className="tabela-data">
              <time dateTime={transacao.data}>{formatarData(transacao.data)}</time>
            </td>
            <td role="cell" className="tabela-descricao">
              {transacao.descricao}
            </td>
            <td role="cell" className="tabela-conta">
              {transacao.conta.nome}
            </td>
            <td role="cell" className={`tabela-categoria ${transacao.categoria ? '' : 'sem-categoria'}`}>
              {transacao.categoria?.nome ?? 'Sem categoria'}
            </td>
            <td role="cell" className="tabela-acoes">
              <div className="acoes">
                <button
                  type="button"
                  className="botao-texto"
                  aria-label={`Editar ${transacao.descricao}`}
                  disabled={!podeEditar}
                  onClick={() => onEditar(transacao)}
                >
                  Editar
                </button>
                <button
                  type="button"
                  className="botao-texto botao-texto-perigo"
                  aria-label={`Apagar ${transacao.descricao}`}
                  onClick={() => onApagar(transacao)}
                >
                  Apagar
                </button>
              </div>
            </td>
            <td role="cell" className={`tabela-valor ${transacao.valorCentavos < 0 ? 'despesa' : 'receita'}`}>
              <span className="valor">{formatarComSinal(transacao.valorCentavos)}</span>
              <small>{transacao.valorCentavos < 0 ? 'Despesa' : 'Receita'}</small>
            </td>
          </tr>
        ))}
      </tbody>
    </table>
  )
}
