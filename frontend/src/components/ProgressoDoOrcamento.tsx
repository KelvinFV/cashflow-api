import type { Orcamento } from '../api/tipos'
import { formatarCentavos } from '../utils/dinheiro'
import { situacaoNaTela, SITUACOES_DO_ORCAMENTO, textoDoRestante, type SituacaoNaTela } from '../utils/orcamentos'
import { Progresso, type Tom } from './Progresso'

const TONS: Record<SituacaoNaTela, Tom> = {
  OK: 'normal',
  ATENCAO: 'atencao',
  NO_LIMITE: 'atencao',
  ESTOURADO: 'ruim',
}

export function ProgressoDoOrcamento({ orcamento }: { orcamento: Orcamento }) {
  const { categoria, percentual, gastoCentavos, limiteCentavos } = orcamento
  const situacao = situacaoNaTela(orcamento)
  return (
    <Progresso
      nome={categoria.nome}
      situacao={SITUACOES_DO_ORCAMENTO[situacao]}
      tom={TONS[situacao]}
      percentual={percentual}
      andamento={`${formatarCentavos(gastoCentavos)} de ${formatarCentavos(limiteCentavos)}`}
      diferenca={textoDoRestante(orcamento)}
    />
  )
}
