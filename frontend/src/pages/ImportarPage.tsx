import { useEffect, useRef } from 'react'
import { CabecalhoDaPagina } from '../components/CabecalhoDaPagina'
import { EtapasDaImportacao } from '../components/importacao/EtapasDaImportacao'
import { PassoArquivo } from '../components/importacao/PassoArquivo'
import { PassoColunas } from '../components/importacao/PassoColunas'
import { PassoPrevia } from '../components/importacao/PassoPrevia'
import { PassoResultado } from '../components/importacao/PassoResultado'
import { useImportacao, type Importacao } from '../hooks/useImportacao'
import { useSessao } from '../hooks/useSessao'
import { conferirLayout } from '../utils/layoutCsv'
import { resumirPrevia } from '../utils/previa'
import { contar } from '../utils/textos'

export function ImportarPage() {
  const { sessao } = useSessao()
  return (
    <>
      <CabecalhoDaPagina
        titulo="Importar"
        descricao="Traga de uma vez as transações do extrato ou da fatura que você baixou do banco."
      />
      {/* A chave descarta tudo se outra pessoa entrar sem a tela ter saído do lugar. */}
      <AssistenteDeImportacao key={sessao?.usuario.id} />
    </>
  )
}

function AssistenteDeImportacao() {
  const importacao = useImportacao()
  const { estado } = importacao
  const ref = useFocoDoPasso(importacao)
  useSoltarForaSemPerderAPagina()

  return (
    <>
      <EtapasDaImportacao atual={estado.passo} />
      <div role="status" className="so-leitor">
        {anuncio(importacao)}
      </div>
      <section ref={ref} className="passo" aria-labelledby="titulo-do-passo">
        {conteudoDoPasso(importacao)}
      </section>
    </>
  )
}

function conteudoDoPasso(importacao: Importacao) {
  const { passo, analise, rascunho, previa, resultado } = importacao.estado
  if (passo === 'resultado' && resultado) {
    return <PassoResultado {...resultado} onRecomecar={() => importacao.mudar({ tipo: 'recomecar' })} />
  }
  if (passo !== 'arquivo' && analise && rascunho) {
    if (passo === 'colunas') {
      return <PassoColunas importacao={importacao} analise={analise} rascunho={rascunho} />
    }
    // A prévia só existe para um layout que já passou pela conferência.
    const { layout } = conferirLayout(rascunho, Infinity)
    if (previa && layout) return <PassoPrevia importacao={importacao} previa={previa} layout={layout} />
  }
  return <PassoArquivo importacao={importacao} />
}

/** O que o leitor de tela ouve quando algo muda sem o foco sair do lugar. */
function anuncio({ analisando, releitura, prevendo, gravando, estado }: Importacao): string {
  if (analisando) return 'Lendo o arquivo…'
  if (releitura.enviando) return 'Relendo o arquivo…'
  if (prevendo) return 'Conferindo as linhas…'
  if (gravando) return 'Importando…'
  const { passo, previa, analise, leitura } = estado
  if (passo === 'previa' && previa) return `${resumirPrevia(previa)}.`
  // Depois de uma releitura, a tabela muda sem o foco sair do lugar.
  if (passo === 'colunas' && analise && leitura) {
    return `Arquivo relido, com ${contar(analise.colunas.length, 'coluna', 'colunas')}.`
  }
  return ''
}

/** Leva o foco ao campo com erro ou, quando o passo muda, ao título dele. */
function useFocoDoPasso({ estado: { passo, previa, erros } }: Importacao) {
  const ref = useRef<HTMLElement>(null)
  const anterior = useRef({ passo, previa })

  useEffect(() => {
    // Uma prévia refeita é outra lista, mesmo sem trocar de passo.
    const refeita = passo === 'previa' && anterior.current.previa !== previa
    const trocou = anterior.current.passo !== passo || refeita
    anterior.current = { passo, previa }
    const comErro = Object.keys(erros.campos).length > 0
    const alvo =
      (comErro && ref.current?.querySelector<HTMLElement>('[aria-invalid="true"]')) ||
      (trocou && document.getElementById('titulo-do-passo'))
    if (alvo) alvo.focus()
  }, [passo, previa, erros])

  return ref
}

/** Errar a área ao soltar faria o navegador abrir o arquivo no lugar do CashFlow. */
function useSoltarForaSemPerderAPagina() {
  useEffect(() => {
    const impedir = (evento: DragEvent) => evento.preventDefault()
    window.addEventListener('dragover', impedir)
    window.addEventListener('drop', impedir)
    return () => {
      window.removeEventListener('dragover', impedir)
      window.removeEventListener('drop', impedir)
    }
  }, [])
}
