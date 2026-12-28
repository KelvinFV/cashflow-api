import type { Meta, MetaRequest, SituacaoDaMeta } from '../api/tipos'
import { formatarCentavos } from './dinheiro'

export const SITUACOES_DA_META: Record<SituacaoDaMeta, string> = {
  EM_ANDAMENTO: 'Em andamento',
  ATRASADA: 'Atrasada',
  CONCLUIDA: 'Concluída',
}

export function textoDoQueFalta({ valorAlvoCentavos, valorGuardadoCentavos }: Meta): string {
  const falta = valorAlvoCentavos - valorGuardadoCentavos
  if (falta > 0) return `Falta ${formatarCentavos(falta)}`
  return falta === 0 ? 'Valor completo' : `${formatarCentavos(-falta)} além da meta`
}

/** Os campos do pedido diferentes de como a meta estava quando o formulário abriu. */
export function soOQueMudou(aberta: Meta, pedido: MetaRequest): Partial<MetaRequest> {
  return {
    ...(pedido.nome !== aberta.nome && { nome: pedido.nome }),
    ...(pedido.valorAlvoCentavos !== aberta.valorAlvoCentavos && { valorAlvoCentavos: pedido.valorAlvoCentavos }),
    ...(pedido.valorGuardadoCentavos !== aberta.valorGuardadoCentavos && {
      valorGuardadoCentavos: pedido.valorGuardadoCentavos,
    }),
    ...(pedido.prazo !== aberta.prazo && { prazo: pedido.prazo }),
  }
}
