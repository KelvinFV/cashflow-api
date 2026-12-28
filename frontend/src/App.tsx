import { QueryClientProvider } from '@tanstack/react-query'
import { useEffect, useRef, useState, type RefObject } from 'react'
import { HashRouter, Navigate, Outlet, Route, Routes } from 'react-router'
import { queryClient } from './api/queryClient'
import { AvisoDoServidor } from './components/AvisoDoServidor'
import { Layout } from './components/Layout'
import { useControleDeAcesso } from './hooks/useAcesso'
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

interface Props {
  /** Se uma tela de acesso esteve aberta antes do app, nesta página. */
  veioDoAcessoRef: RefObject<boolean>
}

function SoComSessao({ veioDoAcessoRef }: Props) {
  return useSessao().sessao ? <Layout veioDoAcessoRef={veioDoAcessoRef} /> : <Navigate to="/entrar" replace />
}

function SoSemSessao({ veioDoAcessoRef }: Props) {
  const { sessao } = useSessao()
  // Quem está em uma visita pode vir aqui criar o próprio cadastro, e ela só termina se der certo.
  const [visitaAberta] = useState(sessao?.usuario.visitante ? sessao : null)
  // Fica aqui, e não nas páginas: ir de Entrar para Criar cadastro durante a espera não pode criar outro visitante.
  const acesso = useControleDeAcesso()
  const jaEntrou = sessao !== null && sessao !== visitaAberta

  useEffect(() => {
    if (!jaEntrou) veioDoAcessoRef.current = true
  }, [jaEntrou, veioDoAcessoRef])

  return jaEntrou ? <Navigate to="/" replace /> : <Outlet context={acesso} />
}

export function App() {
  const veioDoAcessoRef = useRef(false)
  return (
    <QueryClientProvider client={queryClient}>
      <AvisoDoServidor />
      <HashRouter>
        <Routes>
          <Route element={<SoSemSessao veioDoAcessoRef={veioDoAcessoRef} />}>
            <Route path="/entrar" element={<LoginPage />} />
            <Route path="/cadastro" element={<CadastroPage />} />
          </Route>
          <Route element={<SoComSessao veioDoAcessoRef={veioDoAcessoRef} />}>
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
