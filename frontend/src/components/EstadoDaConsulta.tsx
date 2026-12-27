import type { UseQueryResult } from '@tanstack/react-query'
import type { ReactNode } from 'react'
import { mensagemDoErro } from '../api/erros'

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
  consultas: readonly Pick<UseQueryResult, 'error' | 'isFetching' | 'refetch'>[]
  children?: ReactNode
}

export function Falha({ consultas, children }: FalhaProps) {
  const tentando = consultas.some(({ isFetching }) => isFetching)
  return (
    <div role="alert" className="mensagem mensagem-erro falha">
      <p>{mensagemDoErro(consultas[0]?.error)}</p>
      <div className="falha-acoes">
        <button
          type="button"
          className="botao"
          disabled={tentando}
          onClick={() => consultas.forEach((consulta) => void consulta.refetch())}
        >
          {tentando ? 'Tentando…' : 'Tentar de novo'}
        </button>
        {children}
      </div>
    </div>
  )
}

interface Props<T> {
  consulta: UseQueryResult<T>
  /** Outra saída além de tentar de novo, como limpar os filtros. */
  acaoNaFalha?: ReactNode
  children: (dados: T) => ReactNode
}

/** Carregando, falha ou conteúdo. Se só a atualização falhar, o que já estava na tela continua, com o aviso. */
export function EstadoDaConsulta<T>({ consulta, acaoNaFalha, children }: Props<T>) {
  if (consulta.isPending) return <Carregando />
  return (
    <>
      {consulta.isError && <Falha consultas={[consulta]}>{acaoNaFalha}</Falha>}
      {consulta.data !== undefined && children(consulta.data)}
    </>
  )
}
