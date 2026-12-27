import { useState, type FormEvent } from 'react'
import { contas } from '../api/recursos'
import type { Conta, ContaRequest, TipoConta } from '../api/tipos'
import { useAcao } from '../hooks/useAcao'
import { useErrosDeFormulario } from '../hooks/useErrosDeFormulario'
import { camposVazios } from '../utils/formularios'
import { TIPOS_DE_CONTA } from '../utils/textos'
import { AcoesDoFormulario } from './AcoesDoFormulario'
import { Campo } from './Campo'
import { Dialogo } from './Dialogo'
import { MensagemDeErro } from './Mensagens'

interface Props {
  /** Ausente ao criar. */
  conta?: Conta
  onFechar: () => void
  onConcluido: (mensagem: string) => void
}

export function DialogoDeConta({ conta, onFechar, onConcluido }: Props) {
  const [nome, setNome] = useState(conta?.nome ?? '')
  const [tipo, setTipo] = useState<TipoConta>(conta?.tipo ?? 'CORRENTE')
  const { erros, formularioRef, conferir, mostrarErroDaApi } = useErrosDeFormulario(['nome', 'tipo'])
  const { executar, enviando } = useAcao({
    enviar: (pedido: ContaRequest) => (conta ? contas.alterar(conta.id, pedido) : contas.criar(pedido)),
    // O nome da conta aparece em cada transação.
    invalida: conta ? ['contas', 'transacoes'] : ['contas'],
    aoConcluir: () => onConcluido(conta ? 'Conta alterada.' : 'Conta criada.'),
    aoFalhar: mostrarErroDaApi,
  })

  function enviar(evento: FormEvent) {
    evento.preventDefault()
    if (conferir(camposVazios({ nome: [nome, 'Informe o nome da conta.'] }))) executar({ nome, tipo })
  }

  return (
    <Dialogo titulo={conta ? 'Editar conta' : 'Nova conta'} ocupado={enviando} onFechar={onFechar}>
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
        <Campo rotulo="Tipo" erro={erros.campos.tipo}>
          {(atributos) => (
            <select {...atributos} value={tipo} onChange={(evento) => setTipo(evento.target.value as TipoConta)}>
              {Object.entries(TIPOS_DE_CONTA).map(([valor, rotulo]) => (
                <option key={valor} value={valor}>
                  {rotulo}
                </option>
              ))}
            </select>
          )}
        </Campo>
        <MensagemDeErro>{erros.geral}</MensagemDeErro>
        <AcoesDoFormulario
          enviando={enviando}
          confirmar={conta ? 'Salvar' : 'Criar conta'}
          onCancelar={onFechar}
        />
      </form>
    </Dialogo>
  )
}
