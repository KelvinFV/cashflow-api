import type { UseQueryResult } from '@tanstack/react-query'
import { useLayoutEffect, useRef, type ReactNode } from 'react'
import { mensagemDoErro } from '../api/erros'
import { useFalha, type ConsultaComFalha } from '../hooks/useFalha'

export function Carregando() {
  return (
    <div role="status" className="carregando">
      <span className="so-leitor">Carregando…</span>
      <span className="carregando-linha" />
      <span className="carregando-linha" />
      <span className="carregando-linha" />
    </div>
  )
}

interface VazioProps {
  titulo: string
  children?: ReactNode
}

export function Vazio({ titulo, children }: VazioProps) {
  return (
    <div className="vazio">
      <p className="vazio-titulo">{titulo}</p>
      {children}
    </div>
  )
}

interface FalhaProps {
  /** Todas as consultas que falharam: uma mensagem e um botão servem para o conjunto. */
  consultas: readonly ConsultaComFalha[]
  children?: ReactNode
}

export function Falha({ consultas, children }: FalhaProps) {
  const ref = useRef<HTMLDivElement>(null)
  const tentando = consultas.some(({ isFetching }) => isFetching)

  // Quando dá certo, o aviso sai da tela com o botão que está com o foco. No layout effect ele ainda está nela.
  useLayoutEffect(() => {
    const aviso = ref.current
    return () => {
      if (aviso?.contains(document.activeElement)) focarOndeEstava(aviso)
    }
  }, [])

  return (
    <div ref={ref} role="alert" className="mensagem mensagem-erro falha">
      <p>{mensagemDoErro(consultas[0]?.error)}</p>
      <div className="falha-acoes">
        <button
          type="button"
          className="botao"
          // Com disabled, o navegador tiraria o foco do botão no meio da tentativa.
          aria-disabled={tentando}
          onClick={() => {
            if (!tentando) consultas.forEach((consulta) => void consulta.refetch())
          }}
        >
          {tentando ? 'Tentando…' : 'Tentar de novo'}
        </button>
        {children}
      </div>
    </div>
  )
}

/** O bloco em que o aviso estava ou, fora de um bloco, o título da página. */
function focarOndeEstava(aviso: HTMLElement) {
  const bloco = aviso.closest('section')
  if (bloco) bloco.tabIndex = -1
  const destino = bloco ?? document.getElementById('titulo-da-pagina')
  destino?.focus({ preventScroll: true })
}

interface Props<T> {
  consulta: UseQueryResult<T>
  /** Outra saída além de tentar de novo, como limpar os filtros. */
  acaoNaFalha?: ReactNode
  /** A página já mostra esta falha em um aviso que serve para várias consultas. */
  avisoNaPagina?: boolean
  children: (dados: T) => ReactNode
}

/** Carregando, falha ou conteúdo. Se só a atualização falhar, o que já estava na tela continua, com o aviso. */
export function EstadoDaConsulta<T>({ consulta, acaoNaFalha, avisoNaPagina = false, children }: Props<T>) {
  const falha = useFalha(consulta)
  return (
    <>
      {falha && !avisoNaPagina && <Falha consultas={[falha]}>{acaoNaFalha}</Falha>}
      {consulta.isPending && !falha && <Carregando />}
      {consulta.data !== undefined && children(consulta.data)}
    </>
  )
}
