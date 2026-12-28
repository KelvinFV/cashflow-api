import { useState, type FormEvent } from 'react'
import { orcamentos } from '../api/recursos'
import type { Categoria, Orcamento } from '../api/tipos'
import { useAcao } from '../hooks/useAcao'
import { useErrosDeFormulario } from '../hooks/useErrosDeFormulario'
import { seExistir } from '../utils/categorias'
import { lerCentavos, valorParaCampo } from '../utils/dinheiro'
import { nomeDoMes } from '../utils/meses'
import { AcoesDoFormulario } from './AcoesDoFormulario'
import { Campo } from './Campo'
import { CampoDeValor } from './CampoDeValor'
import { Dialogo } from './Dialogo'
import { MensagemDeErro } from './Mensagens'
import { SeletorDeCategoria } from './SeletorDeCategoria'

interface Props {
  mes: string
  /** Ausente ao criar. Depois de criado, só o limite muda. */
  orcamento?: Orcamento
  /** As que ainda não têm orçamento no mês. */
  categorias: Categoria[]
  onFechar: () => void
  onConcluido: (mensagem: string) => void
}

export function DialogoDeOrcamento({ mes, orcamento, categorias, onFechar, onConcluido }: Props) {
  const [escolhida, setEscolhida] = useState<number | null>(null)
  const [limite, setLimite] = useState(orcamento ? valorParaCampo(orcamento.limiteCentavos) : '')
  // Deixa de valer se outra aba apagar a categoria ou criar o orçamento dela.
  const categoriaId = seExistir(escolhida, categorias)
  const { erros, formularioRef, conferir, mostrarErroDaApi } = useErrosDeFormulario(['categoriaId', 'limiteCentavos'])
  const { executar, enviando } = useAcao({
    enviar: (limiteCentavos: number) =>
      orcamento
        ? orcamentos.alterar(orcamento.id, { limiteCentavos })
        : orcamentos.criar({ mes, categoriaId, limiteCentavos }),
    invalida: ['orcamentos'],
    confereNaFalha: ['categorias'],
    aoConcluir: ({ categoria }) =>
      onConcluido(orcamento ? `Limite de ${categoria.nome} alterado.` : `Orçamento de ${categoria.nome} criado.`),
    aoFalhar: mostrarErroDaApi,
  })

  function enviar(evento: FormEvent) {
    evento.preventDefault()
    const problemas: Record<string, string> = {}
    if (!orcamento && categoriaId === null) problemas.categoriaId = 'Escolha a categoria.'
    const lido = lerCentavos(limite, { semTipo: true })
    if (lido.erro !== undefined) problemas.limiteCentavos = lido.erro
    if (conferir(problemas) && lido.centavos !== undefined) executar(lido.centavos)
  }

  return (
    <Dialogo titulo={orcamento ? 'Mudar limite' : 'Novo orçamento'} ocupado={enviando} onFechar={onFechar}>
      <p className="dialogo-texto">
        {orcamento ? (
          <>
            <strong>{orcamento.categoria.nome}</strong> em {nomeDoMes(mes)}.
          </>
        ) : (
          `Quanto você quer gastar, no máximo, em ${nomeDoMes(mes)}.`
        )}
      </p>
      <form ref={formularioRef} onSubmit={enviar} noValidate>
        {!orcamento && (
          <Campo rotulo="Categoria" erro={erros.campos.categoriaId}>
            {(atributos) => (
              <SeletorDeCategoria
                {...atributos}
                opcoes={categorias}
                valor={categoriaId}
                onMudar={setEscolhida}
                opcaoVazia="Escolha a categoria"
              />
            )}
          </Campo>
        )}
        <CampoDeValor
          rotulo="Limite em reais"
          valor={limite}
          erro={erros.campos.limiteCentavos}
          onMudar={setLimite}
        />
        <MensagemDeErro>{erros.geral}</MensagemDeErro>
        <AcoesDoFormulario
          enviando={enviando}
          confirmar={orcamento ? 'Salvar' : 'Criar orçamento'}
          onCancelar={onFechar}
        />
      </form>
    </Dialogo>
  )
}
