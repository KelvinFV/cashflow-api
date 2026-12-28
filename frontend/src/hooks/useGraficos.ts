import { useQuery } from '@tanstack/react-query'
import { ErroApi } from '../api/erros'

async function carregar() {
  try {
    return await import('../components/painel/Graficos')
  } catch {
    // Sem internet ou depois de uma versão nova do site, que troca o nome dos arquivos.
    throw new ErroApi(0, 'O gráfico não carregou. Tente de novo ou recarregue a página.')
  }
}

/** Baixa o código dos gráficos à parte, para quem só entra no app não pagar por ele. */
export function useGraficos() {
  return useQuery({ queryKey: ['graficos'], queryFn: carregar, staleTime: Infinity, structuralSharing: false })
}
