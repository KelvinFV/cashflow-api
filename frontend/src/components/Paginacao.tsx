import { contar } from '../utils/textos'

interface Props {
  /** Começa em 0, como na API. */
  pagina: number
  totalPaginas: number
  totalItens: number
  carregando?: boolean
  /** O que está sendo contado, no singular e no plural. */
  unidade?: readonly [string, string]
  onMudar: (pagina: number) => void
}

export function Paginacao({
  pagina,
  totalPaginas,
  totalItens,
  carregando = false,
  unidade = ['transação', 'transações'],
  onMudar,
}: Props) {
  /** Usa aria-disabled porque disabled tiraria o foco do teclado do botão a cada página. */
  function irPara(nova: number) {
    const parado = carregando || nova < 0 || nova >= totalPaginas
    return { 'aria-disabled': parado, onClick: () => !parado && onMudar(nova) }
  }

  return (
    <nav className="paginacao" aria-label="Páginas">
      <p>
        {contar(totalItens, ...unidade)}
        {totalPaginas > 1 && `, página ${pagina + 1} de ${totalPaginas}`}
      </p>
      {totalPaginas > 1 && (
        <div className="acoes">
          <button type="button" className="botao" {...irPara(pagina - 1)}>
            Anterior
          </button>
          <button type="button" className="botao" {...irPara(pagina + 1)}>
            Próxima
          </button>
        </div>
      )}
    </nav>
  )
}
