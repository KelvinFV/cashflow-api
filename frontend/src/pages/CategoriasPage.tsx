import { categorias } from '../api/recursos'
import type { Categoria } from '../api/tipos'
import { CabecalhoDaPagina } from '../components/CabecalhoDaPagina'
import { DialogoDeCategoria } from '../components/DialogoDeCategoria'
import { DialogoDeExclusao } from '../components/DialogoDeExclusao'
import { EstadoDaConsulta, Vazio } from '../components/EstadoDaConsulta'
import { MensagemDeSucesso } from '../components/Mensagens'
import { useCategorias } from '../hooks/consultas'
import { useDialogo } from '../hooks/useDialogo'

type Aberto = { acao: 'criar' } | { acao: 'renomear' | 'apagar'; categoria: Categoria }

export function CategoriasPage() {
  const consulta = useCategorias()
  const { aberto, mensagem, abrir, fechar, concluir } = useDialogo<Aberto>()

  return (
    <>
      <CabecalhoDaPagina titulo="Categorias" descricao="Os grupos em que você separa receitas e despesas.">
        <button type="button" className="botao botao-primario" onClick={() => abrir({ acao: 'criar' })}>
          Nova categoria
        </button>
      </CabecalhoDaPagina>
      <MensagemDeSucesso>{mensagem}</MensagemDeSucesso>

      <EstadoDaConsulta consulta={consulta}>
        {(lista) =>
          lista.length === 0 ? (
            <Vazio titulo="Nenhuma categoria">
              <p>Crie uma, como Mercado ou Transporte, para organizar suas transações.</p>
            </Vazio>
          ) : (
            <ul className="lista">
              {lista.map((categoria) => (
                <li key={categoria.id}>
                  <div className="lista-texto">
                    <strong>{categoria.nome}</strong>
                  </div>
                  <div className="acoes">
                    <button
                      type="button"
                      className="botao-texto"
                      aria-label={`Renomear ${categoria.nome}`}
                      onClick={() => abrir({ acao: 'renomear', categoria })}
                    >
                      Renomear
                    </button>
                    <button
                      type="button"
                      className="botao-texto botao-texto-perigo"
                      aria-label={`Apagar ${categoria.nome}`}
                      onClick={() => abrir({ acao: 'apagar', categoria })}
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

      {aberto?.acao === 'criar' && <DialogoDeCategoria onFechar={fechar} onConcluido={concluir} />}
      {aberto?.acao === 'renomear' && (
        <DialogoDeCategoria categoria={aberto.categoria} onFechar={fechar} onConcluido={concluir} />
      )}
      {aberto?.acao === 'apagar' && (
        <DialogoDeExclusao
          titulo="Apagar categoria"
          excluir={() => categorias.excluir(aberto.categoria.id)}
          invalida={['categorias', 'transacoes', 'regras']}
          onFechar={fechar}
          onConcluido={() => concluir('Categoria apagada.')}
        >
          <p>
            Apagar <strong>{aberto.categoria.nome}</strong>? As transações dela ficam sem categoria, e as regras e os
            orçamentos dela são apagados.
          </p>
        </DialogoDeExclusao>
      )}
    </>
  )
}
