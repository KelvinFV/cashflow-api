import { useState } from 'react'
import type { Categoria, Conta } from '../api/tipos'
import type { ValoresDoFiltro } from '../hooks/useFiltroDeTransacoes'
import { DATA_MAXIMA, DATA_MINIMA, type ErrosDoPeriodo } from '../utils/datas'
import { Campo } from './Campo'

interface Props {
  valores: ValoresDoFiltro
  erros: ErrosDoPeriodo
  quantidade: number
  contas: Conta[]
  categorias: Categoria[]
  onMudar: (mudanca: Partial<ValoresDoFiltro>) => void
  onLimpar: () => void
}

export function Filtros({ valores, erros, quantidade, contas, categorias, onMudar, onLimpar }: Props) {
  // Só no celular: em telas largas o CSS mostra os campos sempre.
  const [expandido, setExpandido] = useState(false)

  return (
    <section className={`filtros ${expandido ? 'filtros-expandidos' : ''}`} aria-label="Filtros">
      <button
        type="button"
        className="botao filtros-alternar"
        aria-expanded={expandido}
        onClick={() => setExpandido(!expandido)}
      >
        {expandido ? 'Esconder filtros' : 'Filtrar'}
        {quantidade > 0 && ` (${quantidade})`}
      </button>
      <div className="filtros-campos">
        <Campo rotulo="Descrição" className="filtros-texto">
          {(atributos) => (
            <input
              {...atributos}
              type="search"
              placeholder="Buscar por texto"
              maxLength={255}
              value={valores.texto}
              onChange={(evento) => onMudar({ texto: evento.target.value })}
            />
          )}
        </Campo>
        <Campo rotulo="De" erro={erros.de}>
          {(atributos) => (
            <input
              {...atributos}
              type="date"
              min={DATA_MINIMA}
              max={DATA_MAXIMA}
              value={valores.de}
              onChange={(evento) => onMudar({ de: evento.target.value })}
            />
          )}
        </Campo>
        <Campo rotulo="Até" erro={erros.ate}>
          {(atributos) => (
            <input
              {...atributos}
              type="date"
              min={DATA_MINIMA}
              max={DATA_MAXIMA}
              value={valores.ate}
              onChange={(evento) => onMudar({ ate: evento.target.value })}
            />
          )}
        </Campo>
        <Campo rotulo="Conta">
          {(atributos) => (
            <select {...atributos} value={valores.conta} onChange={(evento) => onMudar({ conta: evento.target.value })}>
              <option value="">Todas</option>
              {contas.map(({ id, nome }) => (
                <option key={id} value={id}>
                  {nome}
                </option>
              ))}
            </select>
          )}
        </Campo>
        <Campo rotulo="Categoria">
          {(atributos) => (
            <select
              {...atributos}
              value={valores.categoria}
              onChange={(evento) => onMudar({ categoria: evento.target.value })}
            >
              <option value="">Todas</option>
              <option value="sem">Sem categoria</option>
              {categorias.map(({ id, nome }) => (
                <option key={id} value={id}>
                  {nome}
                </option>
              ))}
            </select>
          )}
        </Campo>
        {quantidade > 0 && (
          <button type="button" className="botao-texto filtros-limpar" onClick={onLimpar}>
            Limpar filtros
          </button>
        )}
      </div>
    </section>
  )
}
