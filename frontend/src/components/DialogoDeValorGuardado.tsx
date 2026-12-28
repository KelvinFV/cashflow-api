import { useState, type FormEvent } from 'react'
import { metas } from '../api/recursos'
import type { Meta } from '../api/tipos'
import { useAcao } from '../hooks/useAcao'
import { useErrosDeFormulario } from '../hooks/useErrosDeFormulario'
import { formatarCentavos, lerCentavos, valorParaCampo } from '../utils/dinheiro'
import { AcoesDoFormulario } from './AcoesDoFormulario'
import { CampoDeValor } from './CampoDeValor'
import { Dialogo } from './Dialogo'
import { MensagemDeErro } from './Mensagens'

interface Props {
  meta: Meta
  onFechar: () => void
  onConcluido: (mensagem: string) => void
}

/** Atalho para o que mais muda em uma meta: abrir, digitar o total e Enter. */
export function DialogoDeValorGuardado({ meta, onFechar, onConcluido }: Props) {
  const [guardado, setGuardado] = useState(valorParaCampo(meta.valorGuardadoCentavos))
  const { erros, formularioRef, conferir, mostrarErroDaApi } = useErrosDeFormulario(['valorGuardadoCentavos'])
  const { executar, enviando } = useAcao({
    enviar: (valorGuardadoCentavos: number) => metas.mudar(meta.id, { valorGuardadoCentavos }),
    invalida: ['metas'],
    aoConcluir: ({ nome, situacao }) =>
      onConcluido(situacao === 'CONCLUIDA' ? `Meta ${nome} concluída.` : `Valor guardado em ${nome} atualizado.`),
    aoFalhar: mostrarErroDaApi,
  })

  function enviar(evento: FormEvent) {
    evento.preventDefault()
    const { centavos, erro } = lerCentavos(guardado, { semTipo: true, aceitaZero: true })
    if (conferir(erro === undefined ? {} : { valorGuardadoCentavos: erro }) && centavos !== undefined) executar(centavos)
  }

  return (
    <Dialogo titulo="Atualizar valor guardado" ocupado={enviando} onFechar={onFechar}>
      <p className="dialogo-texto">
        <strong>{meta.nome}</strong>, meta de {formatarCentavos(meta.valorAlvoCentavos)}.
      </p>
      <form ref={formularioRef} onSubmit={enviar} noValidate>
        <CampoDeValor
          rotulo="Total guardado até agora"
          valor={guardado}
          erro={erros.campos.valorGuardadoCentavos}
          onMudar={setGuardado}
        />
        <MensagemDeErro>{erros.geral}</MensagemDeErro>
        <AcoesDoFormulario enviando={enviando} confirmar="Salvar" onCancelar={onFechar} />
      </form>
    </Dialogo>
  )
}
