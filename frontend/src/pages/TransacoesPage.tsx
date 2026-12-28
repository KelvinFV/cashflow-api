import { useRef } from 'react'
import { Link } from 'react-router'
import { transacoes } from '../api/recursos'
import type { Categoria, Pagina, Transacao } from '../api/tipos'
import { CabecalhoDaPagina } from '../components/CabecalhoDaPagina'
import { DialogoDeEdicao } from '../components/DialogoDeEdicao'
import { DialogoDeExclusao } from '../components/DialogoDeExclusao'
import { DialogoDeLancamento } from '../components/DialogoDeLancamento'
import { DialogoDeRegra } from '../components/DialogoDeRegra'
import { Carregando, EstadoDaConsulta, Falha, Vazio } from '../components/EstadoDaConsulta'
import { Filtros } from '../components/Filtros'
import { MensagemDeSucesso } from '../components/Mensagens'
import { Paginacao } from '../components/Paginacao'
import { TabelaDeTransacoes } from '../components/TabelaDeTransacoes'
import { useCategorias, useContas, useTransacoes } from '../hooks/consultas'
import { useDialogo } from '../hooks/useDialogo'
import { useFalha } from '../hooks/useFalha'
import { useFiltroDeTransacoes } from '../hooks/useFiltroDeTransacoes'
import { formatarData } from '../utils/datas'
import { formatarCentavos } from '../utils/dinheiro'

type Aberto =
  | { acao: 'lancar' }
  | { acao: 'editar' | 'apagar'; transacao: Transacao }
  | { acao: 'criarRegra'; descricao: string; categoria: Categoria }

export function TransacoesPage() {
  const contas = useContas()
  const categorias = useCategorias()
  const { valores, filtro, erros, valido, quantidade, pagina, setPagina, mudar, limpar } = useFiltroDeTransacoes()
  const consulta = useTransacoes(filtro, pagina, valido)
  const { aberto, mensagem, abrir, fechar, concluir } = useDialogo<Aberto>()
  const resultadoRef = useRef<HTMLDivElement>(null)

  // Apagar o último item da última página deixaria a pessoa em uma página que não existe mais.
  const dados = consulta.isPlaceholderData ? undefined : consulta.data
  if (dados && pagina > 0 && pagina >= dados.totalPaginas) setPagina(Math.max(0, dados.totalPaginas - 1))

  const semContas = contas.data?.length === 0
  const falhaDaLista = useFalha(consulta)
  const falhaDasContas = useFalha(contas)
  const falhaDasCategorias = useFalha(categorias)
  const comFalha = [falhaDasContas, falhaDasCategorias].filter((falha) => falha !== null)
  // Sem o servidor, tudo falha junto: um aviso só, que tenta tudo de novo.
  const tudoFalhou = comFalha.length > 0 && falhaDaLista !== null
  const listasProntas = contas.data !== undefined && categorias.data !== undefined

  function mudarPagina(nova: number) {
    setPagina(nova)
    resultadoRef.current?.scrollIntoView?.()
  }

  function aoLancar({ valorCentavos, categoria }: Transacao) {
    const tipo = valorCentavos < 0 ? 'Despesa lançada' : 'Receita lançada'
    concluir(categoria ? `${tipo} em ${categoria.nome}.` : `${tipo} sem categoria.`)
  }

  function aoEditar(antes: Transacao, depois: Transacao, escolheuCategoria: boolean) {
    concluir('Transação alterada.')
    // Sem escolha, uma categoria diferente veio de uma reaplicação: já existe regra para ela.
    if (escolheuCategoria && depois.categoria && depois.categoria.id !== antes.categoria?.id) {
      abrir({ acao: 'criarRegra', descricao: depois.descricao, categoria: depois.categoria })
    }
  }

  function mostrarLista({ itens, totalItens, totalPaginas }: Pagina<Transacao>) {
    if (itens.length === 0) {
      return quantidade > 0 ? (
        <Vazio titulo="Nenhuma transação com esses filtros">
          <button type="button" className="botao" onClick={limpar}>
            Limpar filtros
          </button>
        </Vazio>
      ) : (
        <Vazio titulo="Nenhuma transação ainda">
          <p>Lance a primeira despesa ou receita, ou traga várias de uma vez do extrato do banco.</p>
          <Link className="botao" to="/importar">
            Importar um extrato
          </Link>
        </Vazio>
      )
    }
    return (
      <>
        <TabelaDeTransacoes
          transacoes={itens}
          desatualizada={consulta.isPlaceholderData}
          podeEditar={categorias.data !== undefined}
          onEditar={(transacao) => abrir({ acao: 'editar', transacao })}
          onApagar={(transacao) => abrir({ acao: 'apagar', transacao })}
        />
        <Paginacao
          pagina={pagina}
          totalPaginas={totalPaginas}
          totalItens={totalItens}
          carregando={consulta.isPlaceholderData}
          onMudar={mudarPagina}
        />
      </>
    )
  }

  return (
    <>
      <CabecalhoDaPagina titulo="Transações" descricao="Tudo o que entrou e saiu, da mais recente para a mais antiga.">
        <button
          type="button"
          className="botao botao-primario"
          disabled={!listasProntas || semContas}
          onClick={() => abrir({ acao: 'lancar' })}
        >
          Lançar transação
        </button>
      </CabecalhoDaPagina>
      <MensagemDeSucesso>{mensagem}</MensagemDeSucesso>
      {comFalha.length > 0 && <Falha consultas={tudoFalhou ? [...comFalha, falhaDaLista] : comFalha} />}

      {semContas ? (
        <Vazio titulo="Comece criando uma conta">
          <p>Toda transação pertence a uma conta: a do banco, o cartão ou a carteira.</p>
          <Link className="botao botao-primario" to="/contas">
            Ir para Contas
          </Link>
        </Vazio>
      ) : (
        <>
          <Filtros
            valores={valores}
            erros={erros}
            quantidade={quantidade}
            contas={contas.data ?? []}
            categorias={categorias.data ?? []}
            onMudar={mudar}
            onLimpar={limpar}
          />
          <div ref={resultadoRef} className="resultado">
            {contas.isPending && !falhaDasContas ? (
              <Carregando />
            ) : valido ? (
              <EstadoDaConsulta
                consulta={consulta}
                avisoNaPagina={tudoFalhou}
                acaoNaFalha={
                  quantidade > 0 && (
                    <button type="button" className="botao" onClick={limpar}>
                      Limpar filtros
                    </button>
                  )
                }
              >
                {mostrarLista}
              </EstadoDaConsulta>
            ) : (
              <Vazio titulo="Confira o período para ver as transações" />
            )}
          </div>
        </>
      )}

      {aberto?.acao === 'lancar' && (
        <DialogoDeLancamento
          contas={contas.data ?? []}
          categorias={categorias.data ?? []}
          onFechar={fechar}
          onConcluido={aoLancar}
        />
      )}
      {aberto?.acao === 'editar' && (
        <DialogoDeEdicao
          transacao={aberto.transacao}
          categorias={categorias.data ?? []}
          onFechar={fechar}
          onConcluido={(depois, escolheuCategoria) => aoEditar(aberto.transacao, depois, escolheuCategoria)}
        />
      )}
      {aberto?.acao === 'criarRegra' && (
        <DialogoDeRegra
          titulo="Criar uma regra?"
          introducao={`Transação alterada. As próximas parecidas podem ir para ${aberto.categoria.nome} sozinhas.`}
          inicial={{ texto: aberto.descricao, categoria: aberto.categoria, prioridade: 100 }}
          categorias={categorias.data ?? []}
          ofereceReaplicar
          cancelar="Agora não"
          onFechar={() => concluir('Transação alterada.')}
          onConcluido={concluir}
        />
      )}
      {aberto?.acao === 'apagar' && (
        <DialogoDeExclusao
          titulo="Apagar transação"
          excluir={() => transacoes.excluir(aberto.transacao.id)}
          invalida={['transacoes']}
          onFechar={fechar}
          onConcluido={() => concluir('Transação apagada.')}
        >
          <p>
            Apagar a {aberto.transacao.valorCentavos < 0 ? 'despesa' : 'receita'}{' '}
            <strong>{aberto.transacao.descricao}</strong>, de {formatarCentavos(Math.abs(aberto.transacao.valorCentavos))}{' '}
            em {formatarData(aberto.transacao.data)}? Não dá para desfazer.
          </p>
        </DialogoDeExclusao>
      )}
    </>
  )
}
