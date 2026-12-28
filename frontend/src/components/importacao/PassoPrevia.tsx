import { useRef, useState } from 'react'
import type { LayoutCsv, PreviaDaImportacao } from '../../api/tipos'
import type { Importacao } from '../../hooks/useImportacao'
import { filtrarLinhas, linhasComAviso, linhasMarcadas, type FiltroDaPrevia as Filtro } from '../../utils/previa'
import { contar, formatarNumero } from '../../utils/textos'
import { Vazio } from '../EstadoDaConsulta'
import { MensagemDeErro } from '../Mensagens'
import { Paginacao } from '../Paginacao'
import { FiltroDaPrevia } from './FiltroDaPrevia'
import { TabelaDaPrevia } from './TabelaDaPrevia'
import { TituloDoPasso } from './TituloDoPasso'
import { TotaisDaPrevia } from './TotaisDaPrevia'

/** Um arquivo pode ter 5.000 linhas; desenhar todas travaria o celular. */
const LINHAS_POR_PAGINA = 50

interface Props {
  importacao: Importacao
  previa: PreviaDaImportacao
  layout: LayoutCsv
}

export function PassoPrevia({ importacao, previa, layout }: Props) {
  const { estado, contas, prevendo, gravando, mudar, pedirPrevia, gravar } = importacao
  const { ignoradas, incerta, erros, contaId } = estado
  const [filtro, setFiltro] = useState<Filtro>('TODAS')
  const [pagina, setPagina] = useState(0)
  const listaRef = useRef<HTMLDivElement>(null)

  const linhas = filtrarLinhas(previa, filtro)
  const totalPaginas = Math.ceil(linhas.length / LINHAS_POR_PAGINA)
  // Uma prévia refeita pode ter menos linhas neste filtro.
  const atual = Math.min(pagina, Math.max(0, totalPaginas - 1))
  const visiveis = linhas.slice(atual * LINHAS_POR_PAGINA, (atual + 1) * LINHAS_POR_PAGINA)
  const total = linhasMarcadas(previa, ignoradas).length
  const comAviso = linhasComAviso(previa).length
  const conta = contas.data?.find(({ id }) => id === contaId)
  const travada = gravando || prevendo || incerta

  function mudarFiltro(novo: Filtro) {
    setFiltro(novo)
    setPagina(0)
  }

  function mudarPagina(nova: number) {
    setPagina(nova)
    listaRef.current?.scrollIntoView?.()
  }

  return (
    <>
      <TituloDoPasso titulo="Confira antes de importar">
        Nada foi gravado ainda. As linhas marcadas entram em <strong>{conta?.nome}</strong>; duplicadas e com erro ficam de
        fora.
      </TituloDoPasso>
      <FiltroDaPrevia previa={previa} atual={filtro} onMudar={mudarFiltro} />
      {comAviso > 0 && (
        <p className="mensagem mensagem-aviso">
          {comAviso === 1
            ? '1 linha com aviso veio desmarcada. Leia o motivo e marque só se for mesmo uma transação.'
            : `${formatarNumero(comAviso)} linhas com aviso vieram desmarcadas. Leia o motivo de cada uma e marque só as que forem mesmo transações.`}
        </p>
      )}
      <div className="marcacoes">
        <div role="status" className="marcacoes-resumo">
          <p>
            {previa.novas > 0
              ? `${contar(total, 'marcada', 'marcadas')} para importar`
              : 'Nenhuma transação nova neste arquivo.'}
          </p>
          {previa.novas > 0 && <TotaisDaPrevia previa={previa} ignoradas={ignoradas} />}
        </div>
        {previa.novas > 0 && (
          <div className="acoes">
            <button
              type="button"
              className="botao-texto"
              disabled={travada}
              onClick={() => mudar({ tipo: 'marcarTodas', gravar: true })}
            >
              {comAviso > 0 ? 'Marcar todas, menos com aviso' : 'Marcar todas'}
            </button>
            <button
              type="button"
              className="botao-texto"
              disabled={travada}
              onClick={() => mudar({ tipo: 'marcarTodas', gravar: false })}
            >
              Desmarcar todas
            </button>
          </div>
        )}
      </div>
      <div ref={listaRef} className="resultado">
        {linhas.length === 0 ? (
          <Vazio titulo="Nenhuma linha nesta situação" />
        ) : (
          <>
            <TabelaDaPrevia
              linhas={visiveis}
              ignoradas={ignoradas}
              travada={travada}
              onMarcar={(numero, gravarLinha) => mudar({ tipo: 'marcar', numero, gravar: gravarLinha })}
            />
            <Paginacao
              pagina={atual}
              totalPaginas={totalPaginas}
              totalItens={linhas.length}
              unidade={['linha', 'linhas']}
              onMudar={mudarPagina}
            />
          </>
        )}
      </div>
      {incerta && (
        <div role="alert" className="mensagem mensagem-aviso">
          <p>
            O servidor não confirmou a importação, e ela pode ter sido gravada. Refaça a prévia para saber: é seguro, porque
            o que já entrou aparece como duplicado.
          </p>
        </div>
      )}
      <MensagemDeErro>{erros.geral}</MensagemDeErro>
      <div className="passo-acoes passo-acoes-fixas">
        <button
          type="button"
          className="botao"
          disabled={gravando}
          onClick={() => mudar({ tipo: 'irPara', passo: 'colunas' })}
        >
          Voltar
        </button>
        {incerta ? (
          <button
            type="button"
            className="botao botao-primario"
            aria-disabled={prevendo}
            onClick={() => !prevendo && pedirPrevia(layout)}
          >
            {prevendo ? 'Conferindo…' : 'Refazer a prévia'}
          </button>
        ) : (
          <button
            type="button"
            className="botao botao-primario"
            disabled={total === 0}
            aria-disabled={gravando}
            onClick={() => gravar(layout)}
          >
            {gravando ? 'Importando…' : `Importar ${contar(total, 'transação', 'transações')}`}
          </button>
        )}
      </div>
    </>
  )
}
