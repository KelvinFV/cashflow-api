import { useState, type FormEvent } from 'react'
import { ErroApi } from '../api/erros'
import { transacoes } from '../api/recursos'
import type { Categoria, Transacao } from '../api/tipos'
import { useAcao } from '../hooks/useAcao'
import { useErrosDeFormulario } from '../hooks/useErrosDeFormulario'
import { opcoesDeCategoria, seExistir } from '../utils/categorias'
import { formatarData } from '../utils/datas'
import { formatarComSinal } from '../utils/dinheiro'
import { camposVazios } from '../utils/formularios'
import { AcoesDoFormulario } from './AcoesDoFormulario'
import { Campo } from './Campo'
import { Dialogo } from './Dialogo'
import { MensagemDeErro } from './Mensagens'
import { SeletorDeCategoria } from './SeletorDeCategoria'

interface Props {
  transacao: Transacao
  categorias: Categoria[]
  onFechar: () => void
  onConcluido: (transacao: Transacao, escolheuCategoria: boolean) => void
}

export function DialogoDeEdicao({ transacao, categorias, onFechar, onConcluido }: Props) {
  const [descricao, setDescricao] = useState(transacao.descricao)
  // Indefinida enquanto a pessoa não mexe no seletor; nula é "Sem categoria".
  const [escolhida, setEscolhida] = useState<number | null>()
  const [algoSumiu, setAlgoSumiu] = useState(false)
  // Depois de um 404, só vale o que a lista recarregada trouxer.
  const opcoes = opcoesDeCategoria(categorias, algoSumiu ? null : transacao.categoria)
  // Se a categoria escolhida foi apagada em outra aba, volta a valer a da transação.
  const escolha = escolhida && seExistir(escolhida, opcoes) === null ? undefined : escolhida
  const categoriaNaTela = escolha === undefined ? seExistir(transacao.categoria?.id ?? null, opcoes) : escolha

  const { erros, formularioRef, conferir, mostrarErroDaApi } = useErrosDeFormulario(['descricao', 'categoriaId'])
  const { executar, enviando } = useAcao({
    async enviar() {
      // O PUT substitui os dois campos. Sem escolha, repete a categoria gravada agora, que uma reaplicação
      // de regras pode ter acabado de mudar.
      const categoriaId =
        escolha === undefined ? ((await transacoes.buscar(transacao.id)).categoria?.id ?? null) : escolha
      return transacoes.alterar(transacao.id, { descricao, categoriaId })
    },
    invalida: ['transacoes'],
    confereNaFalha: ['categorias'],
    aoConcluir: (depois) => onConcluido(depois, escolha !== undefined),
    aoFalhar: (erro) => {
      if (erro instanceof ErroApi && erro.status === 404) setAlgoSumiu(true)
      mostrarErroDaApi(erro)
    },
  })

  function enviar(evento: FormEvent) {
    evento.preventDefault()
    if (conferir(camposVazios({ descricao: [descricao, 'Informe a descrição.'] }))) executar()
  }

  return (
    <Dialogo titulo="Editar transação" ocupado={enviando} onFechar={onFechar}>
      <p className="dialogo-texto">
        {formatarComSinal(transacao.valorCentavos)} em {formatarData(transacao.data)}, {transacao.conta.nome}. Para
        mudar valor, data ou conta, apague e lance de novo.
      </p>
      <form ref={formularioRef} onSubmit={enviar} noValidate>
        <Campo rotulo="Descrição" erro={erros.campos.descricao}>
          {(atributos) => (
            <input
              {...atributos}
              maxLength={255}
              autoComplete="off"
              value={descricao}
              onChange={(evento) => setDescricao(evento.target.value)}
            />
          )}
        </Campo>
        <Campo rotulo="Categoria" erro={erros.campos.categoriaId}>
          {(atributos) => (
            <SeletorDeCategoria
              {...atributos}
              opcoes={opcoes}
              valor={categoriaNaTela}
              onMudar={setEscolhida}
              opcaoVazia="Sem categoria"
            />
          )}
        </Campo>
        <MensagemDeErro>{erros.geral}</MensagemDeErro>
        <AcoesDoFormulario enviando={enviando} confirmar="Salvar" onCancelar={onFechar} />
      </form>
    </Dialogo>
  )
}
