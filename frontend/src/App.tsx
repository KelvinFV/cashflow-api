import { QueryClientProvider } from '@tanstack/react-query'
import { HashRouter, Navigate, Outlet, Route, Routes } from 'react-router'
import { queryClient } from './api/queryClient'
import { AvisoDoServidor } from './components/AvisoDoServidor'
import { Layout } from './components/Layout'
import { useSessao } from './hooks/useSessao'
import { CadastroPage } from './pages/CadastroPage'
import { CategoriasPage } from './pages/CategoriasPage'
import { ContasPage } from './pages/ContasPage'
import { ImportarPage } from './pages/ImportarPage'
import { LoginPage } from './pages/LoginPage'
import { MetasPage } from './pages/MetasPage'
import { OrcamentosPage } from './pages/OrcamentosPage'
import { PainelPage } from './pages/PainelPage'
import { RegrasPage } from './pages/RegrasPage'
import { TransacoesPage } from './pages/TransacoesPage'

function SoComSessao() {
  return useSessao().sessao ? <Layout /> : <Navigate to="/entrar" replace />
}

function SoSemSessao() {
  return useSessao().sessao ? <Navigate to="/" replace /> : <Outlet />
}

export function App() {
  return (
    <QueryClientProvider client={queryClient}>
      <AvisoDoServidor />
      <HashRouter>
        <Routes>
          <Route element={<SoSemSessao />}>
            <Route path="/entrar" element={<LoginPage />} />
            <Route path="/cadastro" element={<CadastroPage />} />
          </Route>
          <Route element={<SoComSessao />}>
            <Route index element={<PainelPage />} />
            <Route path="/transacoes" element={<TransacoesPage />} />
            <Route path="/orcamentos" element={<OrcamentosPage />} />
            <Route path="/metas" element={<MetasPage />} />
            <Route path="/importar" element={<ImportarPage />} />
            <Route path="/contas" element={<ContasPage />} />
            <Route path="/categorias" element={<CategoriasPage />} />
            <Route path="/regras" element={<RegrasPage />} />
          </Route>
          <Route path="*" element={<Navigate to="/" replace />} />
        </Routes>
      </HashRouter>
    </QueryClientProvider>
  )
}
