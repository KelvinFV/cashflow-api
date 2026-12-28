import react from '@vitejs/plugin-react'
import { loadEnv } from 'vite'
import { defineConfig } from 'vitest/config'
import { problemaNaUrlDaApi } from './src/utils/urlDaApi.ts'

export default defineConfig(({ command, mode }) => {
  if (command === 'build') {
    const problema = problemaNaUrlDaApi(loadEnv(mode, import.meta.dirname).VITE_API_URL, mode)
    if (problema) throw new Error(problema)
  }

  return {
    // Caminho do GitHub Pages. Em desenvolvimento, o Vite redireciona http://localhost:5173 para cá.
    base: '/cashflow-api/',
    plugins: [react()],
    // Porta fixa: o CORS da API só aceita http://localhost:5173.
    server: { port: 5173, strictPort: true },
    test: {
      environment: 'jsdom',
      setupFiles: './src/test/setup.ts',
      restoreMocks: true,
      // Cada arquivo continua com janela e módulos próprios, mas o jsdom é carregado uma vez por processo, e não uma
      // por arquivo: a suíte leva metade do tempo.
      pool: 'vmForks',
      // Os mais longos atravessam três telas e levam até 4 s; a folga é para a máquina ocupada (backend, build).
      testTimeout: 15_000,
      // O Recharts tem centenas de arquivos. Junto em um só, abrir o Painel nos testes não estoura o tempo.
      deps: { optimizer: { client: { enabled: true, include: ['recharts'] } } },
    },
  }
})
