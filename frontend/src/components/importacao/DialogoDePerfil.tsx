import { useState, type FormEvent } from 'react'
import { perfis } from '../../api/recursos'
import type { LayoutCsv, Perfil, PerfilRequest } from '../../api/tipos'
import { useAcao } from '../../hooks/useAcao'
import { useErrosDeFormulario } from '../../hooks/useErrosDeFormulario'
import { camposVazios } from '../../utils/formularios'
import { separarErrosDoLayout } from '../../utils/errosDaImportacao'
import { AcoesDoFormulario } from '../AcoesDoFormulario'
import { Campo } from '../Campo'
import { Dialogo } from '../Dialogo'
import { MensagemDeErro } from '../Mensagens'

interface Props {
  layout: LayoutCsv
  /** Nomes das colunas do arquivo na tela, da análise. */
  colunas: string[]
  /** Ausente ao criar. */
  perfil?: Perfil
  onFechar: () => void
  onConcluido: (perfil: Perfil) => void
  /** O problema está nas colunas, que ficam fora deste diálogo. */
  onErroNoLayout: (campos: Record<string, string>) => void
}

export function DialogoDePerfil({ layout, colunas, perfil, onFechar, onConcluido, onErroNoLayout }: Props) {
  const [nome, setNome] = useState(perfil?.nome ?? '')
  const { erros, formularioRef, conferir, mostrarErroDaApi } = useErrosDeFormulario(['nome'])
  const { executar, enviando } = useAcao({
    enviar: (pedido: PerfilRequest) => (perfil ? perfis.alterar(perfil.id, pedido) : perfis.criar(pedido)),
    invalida: ['perfis'],
    aoConcluir: onConcluido,
    aoFalhar: (erro) => {
      const { campos } = separarErrosDoLayout(erro, { duasColunas: layout.colunaValor === null })
      if (Object.keys(campos).length > 0) onErroNoLayout(campos)
      else mostrarErroDaApi(erro)
    },
  })

  function enviar(evento: FormEvent) {
    evento.preventDefault()
    if (!conferir(camposVazios({ nome: [nome, 'Informe um nome para o perfil.'] }))) return
    // É pelo cabeçalho que a API reconhece os próximos arquivos.
    executar({ nome, layout, cabecalho: layout.temCabecalho ? colunas : null })
  }

  return (
    <Dialogo titulo={perfil ? 'Atualizar perfil' : 'Salvar perfil'} ocupado={enviando} onFechar={onFechar}>
      <form ref={formularioRef} onSubmit={enviar} noValidate>
        <Campo
          rotulo="Nome do perfil"
          dica={
            perfil
              ? 'O perfil passa a guardar as colunas escolhidas agora.'
              : layout.temCabecalho
                ? 'Da próxima vez, um arquivo igual a este já vem com as colunas certas.'
                : 'Este arquivo não tem os nomes das colunas. Da próxima vez, escolha o perfil na lista.'
          }
          erro={erros.campos.nome}
        >
          {(atributos) => (
            <input
              {...atributos}
              value={nome}
              maxLength={60}
              autoComplete="off"
              placeholder="Ex.: Fatura do cartão"
              onChange={(evento) => setNome(evento.target.value)}
            />
          )}
        </Campo>
        <MensagemDeErro>{erros.geral}</MensagemDeErro>
        <AcoesDoFormulario enviando={enviando} confirmar={perfil ? 'Atualizar' : 'Salvar'} onCancelar={onFechar} />
      </form>
    </Dialogo>
  )
}
