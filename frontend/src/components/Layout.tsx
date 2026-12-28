import { useEffect, useRef } from 'react'
import { NavLink, Outlet, useLocation } from 'react-router'
import { sair } from '../api/sessao'
import { useSessao } from '../hooks/useSessao'
import { Marca } from './Marca'

const PAGINAS = [
  { caminho: '/', nome: 'Transações' },
  { caminho: '/importar', nome: 'Importar' },
  { caminho: '/contas', nome: 'Contas' },
  { caminho: '/categorias', nome: 'Categorias' },
  { caminho: '/regras', nome: 'Regras' },
]

export function Layout() {
  const { sessao } = useSessao()
  const conteudo = useRef<HTMLElement>(null)
  useFocoAoTrocarDePagina()

  return (
    <div className="app">
      <a
        className="pular"
        href="#conteudo"
        // O endereço depois do # é da rota; seguir o link trocaria de página.
        onClick={(evento) => {
          evento.preventDefault()
          conteudo.current?.focus()
        }}
      >
        Pular para o conteúdo
      </a>
      <header className="lateral">
        <Marca />
        <nav aria-label="Principal">
          <ul>
            {PAGINAS.map(({ caminho, nome }) => (
              <li key={caminho}>
                <NavLink to={caminho} end>
                  {nome}
                </NavLink>
              </li>
            ))}
          </ul>
        </nav>
        <div className="usuario">
          <span className="usuario-nome">{sessao?.usuario.nome}</span>
          <button type="button" className="usuario-sair" onClick={sair}>
            Sair
          </button>
        </div>
      </header>
      <main id="conteudo" ref={conteudo} tabIndex={-1}>
        <Outlet />
      </main>
    </div>
  )
}

/** Sem recarregar a página, o navegador não avisa o leitor de tela que o conteúdo mudou. */
function useFocoAoTrocarDePagina() {
  const { pathname } = useLocation()
  const anterior = useRef(pathname)

  useEffect(() => {
    if (anterior.current === pathname) return
    anterior.current = pathname
    document.documentElement.scrollTop = 0
    document.getElementById('titulo-da-pagina')?.focus({ preventScroll: true })
  }, [pathname])
}
