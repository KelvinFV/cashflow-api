import { anosDoSeletor, montarMes, nomeDoMes, NOMES_DOS_MESES, partesDoMes, somarMeses } from '../utils/meses'

interface Props {
  mes: string
  onMudar: (mes: string) => void
}

export function SeletorDeMes({ mes: valor, onMudar }: Props) {
  const { ano, mes } = partesDoMes(valor)

  return (
    <div role="group" aria-label="Mês da página" className="seletor-de-mes">
      <BotaoDeMes rotulo="Mês anterior" destino={somarMeses(valor, -1)} seta="M10 3L5 8l5 5" onMudar={onMudar} />
      <select aria-label="Mês" value={mes} onChange={(evento) => onMudar(montarMes(ano, Number(evento.target.value)))}>
        {NOMES_DOS_MESES.map((nome, i) => (
          <option key={nome} value={i + 1}>
            {nome}
          </option>
        ))}
      </select>
      <select aria-label="Ano" value={ano} onChange={(evento) => onMudar(montarMes(Number(evento.target.value), mes))}>
        {anosDoSeletor(valor).map((opcao) => (
          <option key={opcao} value={opcao}>
            {opcao}
          </option>
        ))}
      </select>
      <BotaoDeMes rotulo="Próximo mês" destino={somarMeses(valor, 1)} seta="M6 3l5 5-5 5" onMudar={onMudar} />
      {/* Quem usa os botões com leitor de tela precisa ouvir em que mês chegou. */}
      <span role="status" className="so-leitor">
        {nomeDoMes(valor)}
      </span>
    </div>
  )
}

interface BotaoProps {
  rotulo: string
  /** Nulo no começo e no fim da faixa. */
  destino: string | null
  seta: string
  onMudar: (mes: string) => void
}

function BotaoDeMes({ rotulo, destino, seta, onMudar }: BotaoProps) {
  return (
    <button
      type="button"
      className="botao"
      aria-label={rotulo}
      title={rotulo}
      disabled={destino === null}
      onClick={() => destino && onMudar(destino)}
    >
      <svg viewBox="0 0 16 16" width="16" height="16" aria-hidden="true">
        <path d={seta} fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" />
      </svg>
    </button>
  )
}
