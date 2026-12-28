import { useEffect, useRef, type RefObject } from 'react'
import { Outlet, useLocation } from 'react-router'
import { sairDoApp } from '../api/visita'
import { useSessao } from '../hooks/useSessao'
import { FaixaDeVisitante } from './FaixaDeVisitante'
import { Marca } from './Marca'
import { Navegacao } from './Navegacao'

interface Props {
  /** Ligado quando a pessoa chega de uma tela de acesso; o Layout o desliga. */
  veioDoAcessoRef: RefObject<boolean>
}

export function Layout({ veioDoAcessoRef }: Props) {
  const { sessao } = useSessao()
  const visitante = sessao?.usuario.visitante
  const conteudo = useRef<HTMLElement>(null)
  useFocoAoTrocarDePagina(veioDoAcessoRef)

  return (
    <div className={visitante ? 'app app-visita' : 'app'}>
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
        <Navegacao />
        <div className="usuario">
          <span className="usuario-nome">{sessao?.usuario.nome}</span>
          <button type="button" className="usuario-sair" onClick={sairDoApp}>
            Sair
          </button>
        </div>
      </header>
      {visitante && <FaixaDeVisitante />}
      <main id="conteudo" ref={conteudo} tabIndex={-1}>
        <Outlet />
      </main>
    </div>
  )
}

/**
 * Sem recarregar a página, o navegador não avisa o leitor de tela que o conteúdo mudou. Entrar no app conta como
 * troca. Abrir ou recarregar a página com a sessão guardada, não: aí o navegador já cuida do foco e do anúncio.
 */
function useFocoAoTrocarDePagina(veioDoAcessoRef: RefObject<boolean>) {
  const { pathname } = useLocation()
  const anterior = useRef(pathname)

  useEffect(() => {
    if (anterior.current === pathname && !veioDoAcessoRef.current) return
    anterior.current = pathname
    veioDoAcessoRef.current = false
    document.documentElement.scrollTop = 0
    document.getElementById('titulo-da-pagina')?.focus({ preventScroll: true })
  }, [pathname, veioDoAcessoRef])
}
