import { QueryClient } from '@tanstack/react-query'
import { podeSerPassageiro, ServidorDormindo } from './erros'

export const queryClient = new QueryClient({
  defaultOptions: {
    queries: {
      staleTime: 30_000,
      // Com o servidor dormindo, o cliente HTTP já repetiu por cerca de 1 minuto.
      retry: (falhas, erro) => falhas < 1 && podeSerPassageiro(erro) && !(erro instanceof ServidorDormindo),
      // O padrão pausa a consulta quando o navegador está sem rede, e a tela ficaria carregando sem explicar.
      networkMode: 'always',
    },
    mutations: { networkMode: 'always' },
  },
})
