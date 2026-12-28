import { useSearchParams } from 'react-router'
import { ehMes, mesAtual } from '../utils/meses'

/** O mês da tela fica no endereço (?mes=aaaa-mm), para voltar e recarregar. Sem ele, ou inválido, é o mês atual. */
export function useMes() {
  const [busca, setBusca] = useSearchParams()
  const pedido = busca.get('mes')
  const mes = ehMes(pedido) ? pedido : mesAtual()

  return {
    mes,
    mudarMes(novo: string) {
      if (novo !== mes) setBusca({ mes: novo })
    },
  }
}
