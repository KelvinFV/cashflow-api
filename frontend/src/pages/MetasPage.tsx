import { metas } from '../api/recursos'
import type { Meta, SituacaoDaMeta } from '../api/tipos'
import { CabecalhoDaPagina } from '../components/CabecalhoDaPagina'
import { DialogoDeExclusao } from '../components/DialogoDeExclusao'
import { DialogoDeMeta } from '../components/DialogoDeMeta'
import { DialogoDeValorGuardado } from '../components/DialogoDeValorGuardado'
import { EstadoDaConsulta, Vazio } from '../components/EstadoDaConsulta'
import { MensagemDeSucesso } from '../components/Mensagens'
import { Progresso, type Tom } from '../components/Progresso'
import { useMetas } from '../hooks/consultas'
import { useDialogo } from '../hooks/useDialogo'
import { formatarData } from '../utils/datas'
import { formatarCentavos } from '../utils/dinheiro'
import { SITUACOES_DA_META, textoDoQueFalta } from '../utils/metas'

type Aberto = { acao: 'criar' } | { acao: 'guardar' | 'editar' | 'apagar'; meta: Meta }

const TONS: Record<SituacaoDaMeta, Tom> = { EM_ANDAMENTO: 'normal', ATRASADA: 'ruim', CONCLUIDA: 'bom' }

export function MetasPage() {
  const consulta = useMetas()
  const { aberto, mensagem, abrir, fechar, concluir } = useDialogo<Aberto>()

  return (
    <>
      <CabecalhoDaPagina titulo="Metas" descricao="O que você quer juntar, até quando e quanto já guardou.">
        <button type="button" className="botao botao-primario" onClick={() => abrir({ acao: 'criar' })}>
          Nova meta
        </button>
      </CabecalhoDaPagina>
      <MensagemDeSucesso>{mensagem}</MensagemDeSucesso>

      <EstadoDaConsulta consulta={consulta}>
        {(lista) =>
          lista.length === 0 ? (
            <Vazio titulo="Nenhuma meta ainda">
              <p>Crie a primeira, como uma viagem ou uma reserva de emergência, e acompanhe quanto falta.</p>
            </Vazio>
          ) : (
            <ul className="lista lista-de-progresso">
              {lista.map((meta) => (
                <ItemDaMeta key={meta.id} meta={meta} onAbrir={(acao) => abrir({ acao, meta })} />
              ))}
            </ul>
          )
        }
      </EstadoDaConsulta>

      {aberto?.acao === 'criar' && <DialogoDeMeta onFechar={fechar} onConcluido={concluir} />}
      {aberto?.acao === 'editar' && <DialogoDeMeta meta={aberto.meta} onFechar={fechar} onConcluido={concluir} />}
      {aberto?.acao === 'guardar' && (
        <DialogoDeValorGuardado meta={aberto.meta} onFechar={fechar} onConcluido={concluir} />
      )}
      {aberto?.acao === 'apagar' && (
        <DialogoDeExclusao
          titulo="Apagar meta"
          excluir={() => metas.excluir(aberto.meta.id)}
          invalida={['metas']}
          onFechar={fechar}
          onConcluido={() => concluir('Meta apagada.')}
        >
          <p>
            Apagar a meta <strong>{aberto.meta.nome}</strong>? Não dá para desfazer.
          </p>
        </DialogoDeExclusao>
      )}
    </>
  )
}

interface ItemProps {
  meta: Meta
  onAbrir: (acao: 'guardar' | 'editar' | 'apagar') => void
}

function ItemDaMeta({ meta, onAbrir }: ItemProps) {
  const { nome, situacao, percentual, valorGuardadoCentavos, valorAlvoCentavos, prazo } = meta
  return (
    <li>
      <Progresso
        nome={nome}
        situacao={SITUACOES_DA_META[situacao]}
        tom={TONS[situacao]}
        percentual={percentual}
        andamento={`${formatarCentavos(valorGuardadoCentavos)} de ${formatarCentavos(valorAlvoCentavos)}`}
        diferenca={textoDoQueFalta(meta)}
      >
        <p className="progresso-prazo">Prazo: {formatarData(prazo)}</p>
      </Progresso>
      <div className="acoes">
        <button
          type="button"
          className="botao-texto"
          aria-label={`Atualizar valor guardado em ${nome}`}
          onClick={() => onAbrir('guardar')}
        >
          Atualizar valor
        </button>
        <button type="button" className="botao-texto" aria-label={`Editar ${nome}`} onClick={() => onAbrir('editar')}>
          Editar
        </button>
        <button
          type="button"
          className="botao-texto botao-texto-perigo"
          aria-label={`Apagar ${nome}`}
          onClick={() => onAbrir('apagar')}
        >
          Apagar
        </button>
      </div>
    </li>
  )
}
