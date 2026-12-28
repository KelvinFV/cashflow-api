import { useEffect, useId, useRef, useState } from 'react'
import { ErroApi, mensagemDoErro } from '../api/erros'
import type { EstadoDoServidor } from '../api/servidor'
import { useAcesso } from '../hooks/useAcesso'
import { useEstadoDoServidor } from '../hooks/useEstadoDoServidor'
import { useSessao } from '../hooks/useSessao'
import { demoLigada } from '../utils/demo'
import { LinkDeAcesso } from './LinkDeAcesso'
import { MensagemDeErro } from './Mensagens'

const ESPERAS: Record<EstadoDoServidor, string> = {
  normal: 'Criando os dados fictícios da sua visita.',
  acordando:
    'O servidor é gratuito e dorme quando ninguém usa. Ele está acordando, o que pode levar até 1 minuto. Você entra assim que ele responder.',
  'sem-resposta':
    'O servidor não respondeu. Ele é gratuito, dorme quando ninguém usa e pode estar acordando, o que leva até 1 minuto. Você entra assim que ele responder.',
}

/** Nas telas Entrar e Criar cadastro. O pedido fica na rota que envolve as duas, em App.tsx. */
export function EntradaDeVisitante() {
  const { sessao, expirou } = useSessao()
  const { emAndamento, visita } = useAcesso()
  const botaoRef = useRef<HTMLButtonElement>(null)
  const idDoBloqueio = useId()
  const preparando = emAndamento === 'visita'
  const enviandoFormulario = emAndamento === 'formulario'
  const bloqueio = enviandoFormulario && <p id={idDoBloqueio}>Espere a resposta do formulário.</p>

  if (sessao) {
    return (
      <div className="mensagem mensagem-aviso">
        <p>
          Sua visita continua aberta. Se você entrar com um cadastro, ela termina e os dados fictícios são apagados.{' '}
          <LinkDeAcesso to="/" aria-describedby={bloqueio ? idDoBloqueio : undefined}>
            Voltar para a visita
          </LinkDeAcesso>
        </p>
        <div role="status">{bloqueio}</div>
      </div>
    )
  }
  if (!demoLigada()) return null

  const rotulo = expirou === 'visita' ? 'Começar outra visita' : 'Entrar como visitante'
  return (
    <section className="visita" aria-labelledby="titulo-da-visita">
      <h2 id="titulo-da-visita">Conheça o CashFlow agora</h2>
      <p>Dados fictícios, sem cadastro.</p>
      {/* aria-disabled, e não disabled: o foco continua no botão durante a espera. */}
      <button
        ref={botaoRef}
        type="button"
        className="botao botao-primario botao-largo"
        aria-disabled={emAndamento !== null}
        aria-describedby={bloqueio ? idDoBloqueio : undefined}
        onClick={visita.executar}
      >
        {preparando ? 'Preparando a visita…' : rotulo}
      </button>
      {preparando && (
        <button
          type="button"
          className="botao botao-largo"
          onClick={() => {
            // Este botão sai da tela; o foco não pode sair junto.
            botaoRef.current?.focus()
            visita.cancelar()
          }}
        >
          Cancelar
        </button>
      )}
      <div role="status">{preparando ? <Espera /> : bloqueio}</div>
      {preparando && <TempoDeEspera />}
      <MensagemDeErro>{visita.erro ? explicar(visita.erro) : undefined}</MensagemDeErro>
    </section>
  )
}

function explicar(erro: Error): string {
  // O 404 é da rota, que só existe com a demonstração ligada na API; a mensagem dele não ajudaria aqui.
  if (erro instanceof ErroApi && erro.status === 404) {
    return 'A entrada como visitante não está disponível agora. Você ainda pode criar um cadastro.'
  }
  return mensagemDoErro(erro)
}

function Espera() {
  return <p className="visita-espera">{ESPERAS[useEstadoDoServidor()]}</p>
}

function TempoDeEspera() {
  const estado = useEstadoDoServidor()
  return estado === 'normal' ? null : <Relogio rotulo={estado === 'acordando' ? 'Acordando' : 'Esperando'} />
}

/** Mostra que a tela não travou, mesmo para quem desliga as animações. O leitor de tela já ouviu a explicação. */
function Relogio({ rotulo }: { rotulo: string }) {
  const [inicio] = useState(Date.now)
  const [agora, setAgora] = useState(inicio)

  useEffect(() => {
    const relogio = setInterval(() => setAgora(Date.now()), 1000)
    return () => clearInterval(relogio)
  }, [])

  return (
    <p className="visita-tempo" aria-hidden="true">
      {rotulo} há {Math.round((agora - inicio) / 1000)} s
    </p>
  )
}
