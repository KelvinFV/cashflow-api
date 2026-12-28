import type { ReactNode } from 'react'
import { useFalha } from '../../hooks/useFalha'
import { useGraficos } from '../../hooks/useGraficos'
import { recarregarPagina } from '../../utils/navegador'
import { Falha } from '../EstadoDaConsulta'

type Graficos = NonNullable<ReturnType<typeof useGraficos>['data']>

interface Props {
  className: string
  children: (graficos: Graficos) => ReactNode
}

/** Lugar do gráfico enquanto o código dele chega. O leitor de tela usa a lista ou a tabela ao lado. */
export function AreaDoGrafico({ className, children }: Props) {
  const consulta = useGraficos()
  const falha = useFalha(consulta)
  if (falha) {
    return (
      <Falha consultas={[falha]}>
        {/* Depois de uma versão nova do site, o arquivo antigo não existe mais e tentar de novo não resolve. */}
        <button type="button" className="botao" onClick={recarregarPagina}>
          Recarregar a página
        </button>
      </Falha>
    )
  }
  return (
    <div className={`${className} ${consulta.data ? '' : 'grafico-esperando'}`} aria-hidden="true">
      {consulta.data && children(consulta.data)}
    </div>
  )
}
