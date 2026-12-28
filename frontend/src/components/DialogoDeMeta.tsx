import { useState, type FormEvent } from 'react'
import { metas } from '../api/recursos'
import type { Meta, MetaRequest } from '../api/tipos'
import { useAcao } from '../hooks/useAcao'
import { useErrosDeFormulario } from '../hooks/useErrosDeFormulario'
import { DATA_MAXIMA, DATA_MINIMA, FORA_DA_FAIXA, foraDaFaixa, hojeLocal } from '../utils/datas'
import { lerCentavos, valorParaCampo } from '../utils/dinheiro'
import { camposVazios } from '../utils/formularios'
import { soOQueMudou } from '../utils/metas'
import { AcoesDoFormulario } from './AcoesDoFormulario'
import { Campo } from './Campo'
import { CampoDeValor } from './CampoDeValor'
import { Dialogo } from './Dialogo'
import { MensagemDeErro } from './Mensagens'

const CAMPOS = ['nome', 'valorAlvoCentavos', 'valorGuardadoCentavos', 'prazo']

interface Props {
  /** Ausente ao criar. */
  meta?: Meta
  onFechar: () => void
  onConcluido: (mensagem: string) => void
}

export function DialogoDeMeta({ meta, onFechar, onConcluido }: Props) {
  const [nome, setNome] = useState(meta?.nome ?? '')
  const [alvo, setAlvo] = useState(meta ? valorParaCampo(meta.valorAlvoCentavos) : '')
  const [guardado, setGuardado] = useState(valorParaCampo(meta?.valorGuardadoCentavos ?? 0))
  const [prazo, setPrazo] = useState(meta?.prazo ?? '')
  const { erros, formularioRef, conferir, mostrarErroDaApi } = useErrosDeFormulario(CAMPOS)
  const { executar, enviando } = useAcao({
    enviar: (pedido: MetaRequest) =>
      meta ? metas.mudar(meta.id, soOQueMudou(meta, pedido)) : metas.criar(pedido),
    invalida: ['metas'],
    aoConcluir: () => onConcluido(meta ? 'Meta alterada.' : 'Meta criada.'),
    aoFalhar: mostrarErroDaApi,
  })

  function enviar(evento: FormEvent) {
    evento.preventDefault()
    const problemas = camposVazios({ nome: [nome, 'Informe o nome da meta.'], prazo: [prazo, 'Informe o prazo.'] })
    // Prazo no passado fica com a API: só ela sabe se a meta já existia, e o hoje dela é o que vale.
    if (foraDaFaixa(prazo)) problemas.prazo = FORA_DA_FAIXA
    const lidoAlvo = lerCentavos(alvo, { semTipo: true })
    const lidoGuardado = lerCentavos(guardado, { semTipo: true, aceitaZero: true })
    if (lidoAlvo.erro !== undefined) problemas.valorAlvoCentavos = lidoAlvo.erro
    if (lidoGuardado.erro !== undefined) problemas.valorGuardadoCentavos = lidoGuardado.erro
    if (!conferir(problemas) || lidoAlvo.centavos === undefined || lidoGuardado.centavos === undefined) return

    executar({
      nome,
      valorAlvoCentavos: lidoAlvo.centavos,
      valorGuardadoCentavos: lidoGuardado.centavos,
      prazo,
    })
  }

  return (
    <Dialogo titulo={meta ? 'Editar meta' : 'Nova meta'} ocupado={enviando} onFechar={onFechar}>
      <form ref={formularioRef} onSubmit={enviar} noValidate>
        <Campo rotulo="Nome" erro={erros.campos.nome}>
          {(atributos) => (
            <input
              {...atributos}
              value={nome}
              maxLength={60}
              autoComplete="off"
              onChange={(evento) => setNome(evento.target.value)}
            />
          )}
        </Campo>
        <div className="campos-lado-a-lado">
          <CampoDeValor
            rotulo="Quanto quer juntar"
            valor={alvo}
            erro={erros.campos.valorAlvoCentavos}
            onMudar={setAlvo}
          />
          <CampoDeValor
            rotulo="Quanto já guardou"
            valor={guardado}
            erro={erros.campos.valorGuardadoCentavos}
            onMudar={setGuardado}
          />
        </div>
        <Campo rotulo="Prazo" erro={erros.campos.prazo}>
          {(atributos) => (
            <input
              {...atributos}
              type="date"
              min={meta ? DATA_MINIMA : hojeLocal()}
              max={DATA_MAXIMA}
              value={prazo}
              onChange={(evento) => setPrazo(evento.target.value)}
            />
          )}
        </Campo>
        <MensagemDeErro>{erros.geral}</MensagemDeErro>
        <AcoesDoFormulario enviando={enviando} confirmar={meta ? 'Salvar' : 'Criar meta'} onCancelar={onFechar} />
      </form>
    </Dialogo>
  )
}
