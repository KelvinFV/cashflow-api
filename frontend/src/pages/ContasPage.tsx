import { contas } from '../api/recursos'
import type { Conta } from '../api/tipos'
import { CabecalhoDaPagina } from '../components/CabecalhoDaPagina'
import { DialogoDeConta } from '../components/DialogoDeConta'
import { DialogoDeExclusao } from '../components/DialogoDeExclusao'
import { EstadoDaConsulta, Vazio } from '../components/EstadoDaConsulta'
import { MensagemDeSucesso } from '../components/Mensagens'
import { useContas } from '../hooks/consultas'
import { useDialogo } from '../hooks/useDialogo'
import { TIPOS_DE_CONTA } from '../utils/textos'

type Aberto = { acao: 'criar' } | { acao: 'editar' | 'apagar'; conta: Conta }

export function ContasPage() {
  const consulta = useContas()
  const { aberto, mensagem, abrir, fechar, concluir } = useDialogo<Aberto>()

  return (
    <>
      <CabecalhoDaPagina titulo="Contas" descricao="De onde o dinheiro sai e para onde ele entra.">
        <button type="button" className="botao botao-primario" onClick={() => abrir({ acao: 'criar' })}>
          Nova conta
        </button>
      </CabecalhoDaPagina>
      <MensagemDeSucesso>{mensagem}</MensagemDeSucesso>

      <EstadoDaConsulta consulta={consulta}>
        {(lista) =>
          lista.length === 0 ? (
            <Vazio titulo="Nenhuma conta ainda">
              <p>Crie a primeira, como a conta do banco, o cartão ou a carteira, para começar a lançar.</p>
            </Vazio>
          ) : (
            <ul className="lista">
              {lista.map((conta) => (
                <li key={conta.id}>
                  <div className="lista-texto">
                    <strong>{conta.nome}</strong>
                    <span>{TIPOS_DE_CONTA[conta.tipo]}</span>
                  </div>
                  <div className="acoes">
                    <button
                      type="button"
                      className="botao-texto"
                      aria-label={`Editar ${conta.nome}`}
                      onClick={() => abrir({ acao: 'editar', conta })}
                    >
                      Editar
                    </button>
                    <button
                      type="button"
                      className="botao-texto botao-texto-perigo"
                      aria-label={`Apagar ${conta.nome}`}
                      onClick={() => abrir({ acao: 'apagar', conta })}
                    >
                      Apagar
                    </button>
                  </div>
                </li>
              ))}
            </ul>
          )
        }
      </EstadoDaConsulta>

      {aberto?.acao === 'criar' && <DialogoDeConta onFechar={fechar} onConcluido={concluir} />}
      {aberto?.acao === 'editar' && (
        <DialogoDeConta conta={aberto.conta} onFechar={fechar} onConcluido={concluir} />
      )}
      {aberto?.acao === 'apagar' && (
        <DialogoDeExclusao
          titulo="Apagar conta"
          excluir={() => contas.excluir(aberto.conta.id)}
          invalida={['contas']}
          onFechar={fechar}
          onConcluido={() => concluir('Conta apagada.')}
        >
          <p>
            Apagar <strong>{aberto.conta.nome}</strong>? Só dá para apagar uma conta sem transações.
          </p>
        </DialogoDeExclusao>
      )}
    </>
  )
}
