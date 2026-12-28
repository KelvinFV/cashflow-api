import { mensagemDoErro } from '../api/erros'
import { orcamentos } from '../api/recursos'
import type { Orcamento } from '../api/tipos'
import { CabecalhoDaPagina } from '../components/CabecalhoDaPagina'
import { DialogoDeExclusao } from '../components/DialogoDeExclusao'
import { DialogoDeOrcamento } from '../components/DialogoDeOrcamento'
import { EstadoDaConsulta, Falha, Vazio } from '../components/EstadoDaConsulta'
import { MensagemDeErro, MensagemDeSucesso } from '../components/Mensagens'
import { ProgressoDoOrcamento } from '../components/ProgressoDoOrcamento'
import { SeletorDeMes } from '../components/SeletorDeMes'
import { useCategorias, useOrcamentos } from '../hooks/consultas'
import { useAcao } from '../hooks/useAcao'
import { useDialogo } from '../hooks/useDialogo'
import { useFalha } from '../hooks/useFalha'
import { useMes } from '../hooks/useMes'
import { nomeDoMes, somarMeses } from '../utils/meses'
import { categoriasSemOrcamento, resumirCopia } from '../utils/orcamentos'

type Aberto = { acao: 'criar' } | { acao: 'mudar' | 'apagar'; orcamento: Orcamento }

export function OrcamentosPage() {
  const { mes, mudarMes } = useMes()

  return (
    <>
      <CabecalhoDaPagina titulo="Orçamentos" descricao="Quanto você quer gastar, no máximo, em cada categoria por mês.">
        <SeletorDeMes mes={mes} onMudar={mudarMes} />
      </CabecalhoDaPagina>
      {/* A chave fecha diálogos e mensagens do mês antigo quando o mês muda. */}
      <OrcamentosDoMes key={mes} mes={mes} />
    </>
  )
}

function OrcamentosDoMes({ mes }: { mes: string }) {
  const consulta = useOrcamentos(mes)
  const categorias = useCategorias()
  const falhaDosOrcamentos = useFalha(consulta)
  const falhaDasCategorias = useFalha(categorias)
  // Sem o servidor, tudo falha junto: um aviso só, que tenta tudo de novo.
  const tudoFalhou = falhaDosOrcamentos !== null && falhaDasCategorias !== null
  const { aberto, mensagem, abrir, fechar, avisar, concluir } = useDialogo<Aberto>()
  const anterior = somarMeses(mes, -1)
  const copia = useAcao({
    enviar: () => orcamentos.copiar(mes),
    invalida: ['orcamentos'],
    aoConcluir: ({ copiados }) => anterior && avisar(resumirCopia(copiados, anterior)),
  })

  const prontas = consulta.data !== undefined && categorias.data !== undefined
  const livres = categoriasSemOrcamento(categorias.data ?? [], consulta.data ?? [])

  function abrirDialogo(dialogo: Aberto) {
    copia.limparErro()
    abrir(dialogo)
  }

  return (
    <>
      <div className="acoes-do-mes">
        <button
          type="button"
          className="botao botao-primario"
          disabled={!prontas || livres.length === 0}
          onClick={() => abrirDialogo({ acao: 'criar' })}
        >
          Novo orçamento
        </button>
        {anterior && (
          <button
            type="button"
            className="botao"
            disabled={copia.enviando}
            onClick={() => {
              avisar(undefined)
              copia.executar()
            }}
          >
            {copia.enviando ? 'Copiando…' : `Copiar de ${nomeDoMes(anterior)}`}
          </button>
        )}
        {prontas && livres.length === 0 && <p>Todas as categorias já têm orçamento neste mês.</p>}
      </div>
      <MensagemDeSucesso>{mensagem}</MensagemDeSucesso>
      <MensagemDeErro>{copia.erro && !copia.enviando ? mensagemDoErro(copia.erro) : undefined}</MensagemDeErro>
      {falhaDasCategorias && (
        <Falha consultas={falhaDosOrcamentos ? [falhaDosOrcamentos, falhaDasCategorias] : [falhaDasCategorias]} />
      )}

      <EstadoDaConsulta consulta={consulta} avisoNaPagina={tudoFalhou}>
        {(lista) =>
          lista.length === 0 ? (
            <Vazio titulo={`Nenhum orçamento em ${nomeDoMes(mes)}`}>
              <p>Crie um limite para uma categoria, como Mercado, ou copie os do mês anterior.</p>
            </Vazio>
          ) : (
            <ul className="lista lista-de-progresso">
              {lista.map((orcamento) => (
                <li key={orcamento.id}>
                  <ProgressoDoOrcamento orcamento={orcamento} />
                  <div className="acoes">
                    <button
                      type="button"
                      className="botao-texto"
                      aria-label={`Mudar limite de ${orcamento.categoria.nome}`}
                      onClick={() => abrirDialogo({ acao: 'mudar', orcamento })}
                    >
                      Mudar limite
                    </button>
                    <button
                      type="button"
                      className="botao-texto botao-texto-perigo"
                      aria-label={`Apagar orçamento de ${orcamento.categoria.nome}`}
                      onClick={() => abrirDialogo({ acao: 'apagar', orcamento })}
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

      {aberto?.acao === 'criar' && (
        <DialogoDeOrcamento mes={mes} categorias={livres} onFechar={fechar} onConcluido={concluir} />
      )}
      {aberto?.acao === 'mudar' && (
        <DialogoDeOrcamento
          mes={mes}
          orcamento={aberto.orcamento}
          categorias={livres}
          onFechar={fechar}
          onConcluido={concluir}
        />
      )}
      {aberto?.acao === 'apagar' && (
        <DialogoDeExclusao
          titulo="Apagar orçamento"
          excluir={() => orcamentos.excluir(aberto.orcamento.id)}
          invalida={['orcamentos']}
          onFechar={fechar}
          onConcluido={() => concluir('Orçamento apagado.')}
        >
          <p>
            Apagar o orçamento de <strong>{aberto.orcamento.categoria.nome}</strong> em {nomeDoMes(mes)}? As transações
            continuam como estão.
          </p>
        </DialogoDeExclusao>
      )}
    </>
  )
}
