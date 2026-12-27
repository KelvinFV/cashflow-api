import { useState, type FormEvent } from 'react'
import { categorias } from '../api/recursos'
import type { Categoria, CategoriaRequest } from '../api/tipos'
import { useAcao } from '../hooks/useAcao'
import { useErrosDeFormulario } from '../hooks/useErrosDeFormulario'
import { camposVazios } from '../utils/formularios'
import { AcoesDoFormulario } from './AcoesDoFormulario'
import { Campo } from './Campo'
import { Dialogo } from './Dialogo'
import { MensagemDeErro } from './Mensagens'

interface Props {
  /** Ausente ao criar. */
  categoria?: Categoria
  onFechar: () => void
  onConcluido: (mensagem: string) => void
}

export function DialogoDeCategoria({ categoria, onFechar, onConcluido }: Props) {
  const [nome, setNome] = useState(categoria?.nome ?? '')
  const { erros, formularioRef, conferir, mostrarErroDaApi } = useErrosDeFormulario(['nome'])
  const { executar, enviando } = useAcao({
    enviar: (pedido: CategoriaRequest) =>
      categoria ? categorias.alterar(categoria.id, pedido) : categorias.criar(pedido),
    // O nome da categoria aparece nas transações e nas regras.
    invalida: categoria ? ['categorias', 'transacoes', 'regras'] : ['categorias'],
    aoConcluir: () => onConcluido(categoria ? 'Categoria renomeada.' : 'Categoria criada.'),
    aoFalhar: mostrarErroDaApi,
  })

  function enviar(evento: FormEvent) {
    evento.preventDefault()
    if (conferir(camposVazios({ nome: [nome, 'Informe o nome da categoria.'] }))) executar({ nome })
  }

  return (
    <Dialogo titulo={categoria ? 'Renomear categoria' : 'Nova categoria'} ocupado={enviando} onFechar={onFechar}>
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
        <MensagemDeErro>{erros.geral}</MensagemDeErro>
        <AcoesDoFormulario
          enviando={enviando}
          confirmar={categoria ? 'Salvar' : 'Criar categoria'}
          onCancelar={onFechar}
        />
      </form>
    </Dialogo>
  )
}
