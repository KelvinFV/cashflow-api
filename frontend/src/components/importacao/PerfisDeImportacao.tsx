import { mensagemDoErro } from '../../api/erros'
import type { Perfil } from '../../api/tipos'
import { usePerfis } from '../../hooks/consultas'
import type { AvisoDoPerfil } from '../../utils/estadoDaImportacao'
import { Campo } from '../Campo'

interface Props {
  perfilId: number | null
  aviso?: AvisoDoPerfil
  sinalInvertido: boolean
  /** O arquivo está sendo relido: as escolhas da tela ainda vão mudar. */
  travado: boolean
  onAplicar: (perfil: Perfil | null) => void
  onSalvar: (perfil?: Perfil) => void
  onApagar: (perfil: Perfil) => void
}

/** Perfis são opcionais: se a lista falhar, a importação continua sem eles. */
export function PerfisDeImportacao(props: Props) {
  const { perfilId, aviso, sinalInvertido, travado, onAplicar, onSalvar, onApagar } = props
  const consulta = usePerfis()
  const lista = consulta.data ?? []
  const atual = lista.find(({ id }) => id === perfilId)

  return (
    <div className="perfis">
      <div role="status" className="perfis-avisos">
        {aviso && <p className={`mensagem mensagem-${aviso.tom}`}>{aviso.texto}</p>}
        {perfilId !== null && sinalInvertido && (
          <p className="mensagem mensagem-aviso">
            <strong>Com este perfil, o sinal está invertido.</strong> O que está positivo no arquivo entra como despesa, e
            o que está negativo, como receita.
          </p>
        )}
      </div>
      {consulta.isError && (
        <div className="mensagem mensagem-aviso falha" role="alert">
          <p>Não deu para carregar seus perfis salvos. {mensagemDoErro(consulta.error)}</p>
          <button type="button" className="botao" disabled={consulta.isFetching} onClick={() => void consulta.refetch()}>
            Tentar de novo
          </button>
        </div>
      )}
      {lista.length > 0 && (
        <Campo rotulo="Perfil salvo">
          {(atributos) => (
            <select
              {...atributos}
              value={atual?.id ?? ''}
              onChange={(evento) => onAplicar(lista.find(({ id }) => id === Number(evento.target.value)) ?? null)}
            >
              <option value="">Nenhum, usar a sugestão</option>
              {lista.map(({ id, nome }) => (
                <option key={id} value={id}>
                  {nome}
                </option>
              ))}
            </select>
          )}
        </Campo>
      )}
      <div className="perfis-acoes">
        <button type="button" className="botao-texto" disabled={travado} onClick={() => onSalvar()}>
          Salvar estas escolhas como perfil
        </button>
        {atual && (
          <>
            <button type="button" className="botao-texto" disabled={travado} onClick={() => onSalvar(atual)}>
              Atualizar perfil
            </button>
            <button
              type="button"
              className="botao-texto botao-texto-perigo"
              disabled={travado}
              onClick={() => onApagar(atual)}
            >
              Apagar perfil
            </button>
          </>
        )}
      </div>
    </div>
  )
}
