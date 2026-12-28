import { Link } from 'react-router'
import { mensagemDoErro } from '../api/erros'
import { regras } from '../api/recursos'
import type { Regra } from '../api/tipos'
import { CabecalhoDaPagina } from '../components/CabecalhoDaPagina'
import { DialogoDeExclusao } from '../components/DialogoDeExclusao'
import { DialogoDeRegra } from '../components/DialogoDeRegra'
import { EstadoDaConsulta, Falha, Vazio } from '../components/EstadoDaConsulta'
import { MensagemDeErro, MensagemDeSucesso } from '../components/Mensagens'
import { useCategorias, useRegras } from '../hooks/consultas'
import { useAcao } from '../hooks/useAcao'
import { useDialogo } from '../hooks/useDialogo'
import { useFalha } from '../hooks/useFalha'
import { resumirReaplicacao } from '../utils/textos'

type Aberto = { acao: 'criar' } | { acao: 'editar' | 'apagar'; regra: Regra }

export function RegrasPage() {
  const consulta = useRegras()
  const categorias = useCategorias()
  const falhaDasRegras = useFalha(consulta)
  const falhaDasCategorias = useFalha(categorias)
  const tudoFalhou = falhaDasRegras !== null && falhaDasCategorias !== null
  const { aberto, mensagem, abrir, fechar, avisar, concluir } = useDialogo<Aberto>()
  const reaplicacao = useAcao({
    enviar: regras.reaplicar,
    invalida: ['transacoes'],
    aoConcluir: (resultado) => avisar(resumirReaplicacao(resultado)),
  })
  const semCategorias = categorias.data?.length === 0

  /** O erro da última reaplicação não tem a ver com a próxima ação. */
  function iniciar(dialogo: Aberto) {
    reaplicacao.limparErro()
    abrir(dialogo)
  }

  return (
    <>
      <CabecalhoDaPagina
        titulo="Regras"
        descricao="Escolhem a categoria pela descrição. Se mais de uma servir, vale a de prioridade com número menor."
      >
        <button
          type="button"
          className="botao botao-primario"
          disabled={!categorias.data || semCategorias}
          onClick={() => iniciar({ acao: 'criar' })}
        >
          Nova regra
        </button>
      </CabecalhoDaPagina>
      <MensagemDeSucesso>{mensagem}</MensagemDeSucesso>
      {falhaDasCategorias && (
        <Falha consultas={falhaDasRegras ? [falhaDasRegras, falhaDasCategorias] : [falhaDasCategorias]} />
      )}
      {semCategorias && (
        <p className="mensagem mensagem-aviso">
          Toda regra aponta para uma categoria. <Link to="/categorias">Crie uma categoria</Link> primeiro.
        </p>
      )}

      <EstadoDaConsulta consulta={consulta} avisoNaPagina={tudoFalhou}>
        {(lista) =>
          lista.length === 0 ? (
            <Vazio titulo="Nenhuma regra ainda">
              <p>Exemplo: quando a descrição contém “padaria”, usar a categoria Alimentação.</p>
            </Vazio>
          ) : (
            <>
              <ol className="lista">
                {lista.map((regra) => (
                  <li key={regra.id}>
                    <div className="lista-texto">
                      <strong>“{regra.texto}”</strong>
                      <span>
                        vai para {regra.categoria.nome}, prioridade {regra.prioridade}
                      </span>
                    </div>
                    <div className="acoes">
                      <button
                        type="button"
                        className="botao-texto"
                        aria-label={`Editar regra ${regra.texto}`}
                        disabled={!categorias.data}
                        onClick={() => iniciar({ acao: 'editar', regra })}
                      >
                        Editar
                      </button>
                      <button
                        type="button"
                        className="botao-texto botao-texto-perigo"
                        aria-label={`Apagar regra ${regra.texto}`}
                        onClick={() => iniciar({ acao: 'apagar', regra })}
                      >
                        Apagar
                      </button>
                    </div>
                  </li>
                ))}
              </ol>
              <section className="reaplicar">
                <p>Regras novas valem para os próximos lançamentos. Categorias escolhidas à mão nunca mudam.</p>
                <button
                  type="button"
                  className="botao"
                  disabled={reaplicacao.enviando}
                  onClick={() => {
                    avisar(undefined)
                    reaplicacao.executar()
                  }}
                >
                  {reaplicacao.enviando ? 'Reaplicando…' : 'Reaplicar às transações antigas'}
                </button>
                <MensagemDeErro>{reaplicacao.erro ? mensagemDoErro(reaplicacao.erro) : undefined}</MensagemDeErro>
              </section>
            </>
          )
        }
      </EstadoDaConsulta>

      {aberto?.acao === 'criar' && (
        <DialogoDeRegra
          titulo="Nova regra"
          categorias={categorias.data ?? []}
          onFechar={fechar}
          onConcluido={concluir}
        />
      )}
      {aberto?.acao === 'editar' && (
        <DialogoDeRegra
          titulo="Editar regra"
          regraId={aberto.regra.id}
          inicial={aberto.regra}
          categorias={categorias.data ?? []}
          onFechar={fechar}
          onConcluido={concluir}
        />
      )}
      {aberto?.acao === 'apagar' && (
        <DialogoDeExclusao
          titulo="Apagar regra"
          excluir={() => regras.excluir(aberto.regra.id)}
          invalida={['regras']}
          onFechar={fechar}
          onConcluido={() => concluir('Regra apagada.')}
        >
          <p>
            Apagar a regra <strong>“{aberto.regra.texto}”</strong>? As transações já categorizadas por ela não mudam.
          </p>
        </DialogoDeExclusao>
      )}
    </>
  )
}
