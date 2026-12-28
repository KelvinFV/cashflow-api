import { useEffect, useRef, useState } from 'react'
import { NavLink, useLocation } from 'react-router'

interface Pagina {
  caminho: string
  nome: string
}

const PRINCIPAIS: Pagina[] = [
  { caminho: '/', nome: 'Painel' },
  { caminho: '/transacoes', nome: 'Transações' },
  { caminho: '/orcamentos', nome: 'Orçamentos' },
  { caminho: '/metas', nome: 'Metas' },
]
const OUTRAS: Pagina[] = [
  { caminho: '/importar', nome: 'Importar' },
  { caminho: '/contas', nome: 'Contas' },
  { caminho: '/categorias', nome: 'Categorias' },
  { caminho: '/regras', nome: 'Regras' },
]

/** No computador, uma lista só. No celular, as páginas de OUTRAS ficam atrás do botão "Mais". */
export function Navegacao() {
  const { pathname } = useLocation()
  const [aberto, setAberto] = useState(false)
  // Ao mudar de página, até pelo Voltar do navegador, o menu se fecha.
  const [paginaAnterior, setPaginaAnterior] = useState(pathname)
  if (paginaAnterior !== pathname) {
    setPaginaAnterior(pathname)
    setAberto(false)
  }
  const navRef = useRef<HTMLElement>(null)
  const botaoRef = useRef<HTMLButtonElement>(null)
  const atual = OUTRAS.find(({ caminho }) => caminho === pathname)

  useEffect(() => {
    if (!aberto) return
    const fecharSeFora = ({ target }: Event) => {
      if (target instanceof Node && !navRef.current?.contains(target)) setAberto(false)
    }
    document.addEventListener('pointerdown', fecharSeFora)
    document.addEventListener('focusin', fecharSeFora)
    return () => {
      document.removeEventListener('pointerdown', fecharSeFora)
      document.removeEventListener('focusin', fecharSeFora)
    }
  }, [aberto])

  function fecharEVoltarAoBotao() {
    setAberto(false)
    botaoRef.current?.focus()
  }

  return (
    <nav
      ref={navRef}
      aria-label="Principal"
      className={aberto ? 'nav-aberta' : undefined}
      onKeyDown={(evento) => {
        if (aberto && evento.key === 'Escape') fecharEVoltarAoBotao()
      }}
    >
      <ul className="nav-principais">
        {PRINCIPAIS.map((pagina) => (
          <ItemDaNavegacao key={pagina.caminho} {...pagina} onClick={() => setAberto(false)} />
        ))}
      </ul>
      <button
        ref={botaoRef}
        type="button"
        className={`nav-mais ${atual ? 'nav-mais-atual' : ''}`}
        aria-expanded={aberto}
        aria-controls="outras-paginas"
        onClick={() => setAberto(!aberto)}
      >
        Mais
        {atual && <span className="so-leitor">, página atual: {atual.nome}</span>}
        <svg viewBox="0 0 10 10" aria-hidden="true">
          <path d="M1 7l4-4 4 4" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" />
        </svg>
      </button>
      <ul id="outras-paginas" className="nav-outras">
        {OUTRAS.map((pagina) => (
          <ItemDaNavegacao
            key={pagina.caminho}
            {...pagina}
            // O link com o foco some com o menu. Se a página mudar, ela leva o foco para o título.
            onClick={() => aberto && fecharEVoltarAoBotao()}
          />
        ))}
      </ul>
    </nav>
  )
}

function ItemDaNavegacao({ caminho, nome, onClick }: Pagina & { onClick: () => void }) {
  return (
    <li>
      <NavLink to={caminho} end onClick={onClick}>
        {nome}
      </NavLink>
    </li>
  )
}
