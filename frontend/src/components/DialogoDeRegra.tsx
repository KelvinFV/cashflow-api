import { useState, type FormEvent } from 'react'
import { ErroApi, mensagemDoErro } from '../api/erros'
import { regras } from '../api/recursos'
import type { Categoria, RegraRequest } from '../api/tipos'
import { useAcao } from '../hooks/useAcao'
import { useErrosDeFormulario } from '../hooks/useErrosDeFormulario'
import { opcoesDeCategoria, seExistir } from '../utils/categorias'
import { camposVazios } from '../utils/formularios'
import { limitar, resumirReaplicacao } from '../utils/textos'
import { AcoesDoFormulario } from './AcoesDoFormulario'
import { Campo } from './Campo'
import { Dialogo } from './Dialogo'
import { MensagemDeErro } from './Mensagens'
import { SeletorDeCategoria } from './SeletorDeCategoria'

const CAMPOS = ['texto', 'categoriaId', 'prioridade']
const MAXIMO_DO_TEXTO = 200

interface Props {
  titulo: string
  introducao?: string
  /** Presente ao editar; ausente ao criar. */
  regraId?: number
  inicial?: { texto: string; categoria: Categoria | null; prioridade: number }
  categorias: Categoria[]
  /** Mostra a opção de aplicar a regra nova também às transações antigas. */
  ofereceReaplicar?: boolean
  cancelar?: string
  onFechar: () => void
  onConcluido: (mensagem: string) => void
}

export function DialogoDeRegra(props: Props) {
  const { regraId, inicial, onFechar, onConcluido } = props
  const [texto, setTexto] = useState(() => limitar(inicial?.texto ?? '', MAXIMO_DO_TEXTO))
  const [categoriaEscolhida, setCategoriaEscolhida] = useState(inicial?.categoria?.id ?? null)
  const [algoSumiu, setAlgoSumiu] = useState(false)
  // Depois de um 404, só vale o que a lista recarregada trouxer.
  const opcoes = opcoesDeCategoria(props.categorias, algoSumiu ? null : inicial?.categoria)
  const categoriaId = seExistir(categoriaEscolhida, opcoes)
  const [prioridade, setPrioridade] = useState(String(inicial?.prioridade ?? 100))
  const [reaplicar, setReaplicar] = useState(false)
  const [gravada, setGravada] = useState(false)
  const [erroAoReaplicar, setErroAoReaplicar] = useState<string>()
  const { erros, formularioRef, conferir, mostrarErroDaApi } = useErrosDeFormulario(CAMPOS)

  const reaplicacao = useAcao({
    enviar: regras.reaplicar,
    invalida: ['transacoes'],
    aoConcluir: (resultado) => onConcluido(`Regra criada. ${resumirReaplicacao(resultado)}`),
    aoFalhar: (erro) => setErroAoReaplicar(mensagemDoErro(erro)),
  })
  const gravacao = useAcao({
    enviar: (pedido: RegraRequest) => (regraId ? regras.alterar(regraId, pedido) : regras.criar(pedido)),
    invalida: ['regras'],
    confereNaFalha: ['categorias'],
    aoConcluir: () => {
      if (!reaplicar) return onConcluido(regraId ? 'Regra alterada.' : 'Regra criada.')
      setGravada(true)
      reaplicacao.executar()
    },
    aoFalhar: (erro) => {
      if (erro instanceof ErroApi && erro.status === 404) setAlgoSumiu(true)
      mostrarErroDaApi(erro)
    },
  })
  const enviando = gravacao.enviando || gravada

  function enviar(evento: FormEvent) {
    evento.preventDefault()
    const problemas = camposVazios({
      texto: [texto, 'Informe o texto que a descrição deve conter.'],
      categoriaId: [String(categoriaId ?? ''), 'Informe a categoria.'],
    })
    if (!/^\d{1,4}$/.test(prioridade.trim())) {
      problemas.prioridade = 'A prioridade precisa ser um número inteiro entre 0 e 9999.'
    }
    if (!enviando && conferir(problemas)) gravacao.executar({ texto, categoriaId, prioridade: Number(prioridade) })
  }

  // A regra já existe: tentar de novo só pode repetir a reaplicação, senão ela seria criada duas vezes.
  if (erroAoReaplicar) {
    const fechar = () => onConcluido('Regra criada.')
    return (
      // A chave faz deste um diálogo novo: ao abrir, ele recebe o foco, que estava em um botão que sumiu.
      <Dialogo
        key="reaplicacao"
        titulo="Regra criada, mas não reaplicada"
        ocupado={reaplicacao.enviando}
        onFechar={fechar}
      >
        <p className="dialogo-texto">A regra já vale para os próximos lançamentos. Falta aplicá-la aos antigos.</p>
        <MensagemDeErro>{reaplicacao.enviando ? undefined : erroAoReaplicar}</MensagemDeErro>
        <div className="dialogo-acoes">
          <button type="button" className="botao" disabled={reaplicacao.enviando} onClick={fechar}>
            Fechar
          </button>
          <button
            type="button"
            className="botao botao-primario"
            // disabled tiraria o foco daqui; useAcao já ignora um segundo clique.
            aria-disabled={reaplicacao.enviando}
            onClick={() => reaplicacao.executar()}
          >
            {reaplicacao.enviando ? 'Reaplicando…' : 'Reaplicar de novo'}
          </button>
        </div>
      </Dialogo>
    )
  }

  return (
    <Dialogo titulo={props.titulo} ocupado={enviando} onFechar={onFechar}>
      {props.introducao && <p className="dialogo-texto">{props.introducao}</p>}
      <form ref={formularioRef} onSubmit={enviar} noValidate>
        <Campo
          rotulo="Quando a descrição contém"
          dica="Maiúsculas e acentos não fazem diferença. Um trecho curto pega mais transações."
          erro={erros.campos.texto}
        >
          {(atributos) => (
            <input
              {...atributos}
              value={texto}
              maxLength={MAXIMO_DO_TEXTO}
              onChange={(evento) => setTexto(evento.target.value)}
            />
          )}
        </Campo>
        <div className="campos-lado-a-lado">
          <Campo rotulo="Usar a categoria" erro={erros.campos.categoriaId}>
            {(atributos) => (
              <SeletorDeCategoria
                {...atributos}
                opcoes={opcoes}
                valor={categoriaId}
                onMudar={setCategoriaEscolhida}
                opcaoVazia="Escolha a categoria"
              />
            )}
          </Campo>
          <Campo rotulo="Prioridade" dica="De 0 a 9999. A menor vale primeiro." erro={erros.campos.prioridade}>
            {(atributos) => (
              <input
                {...atributos}
                inputMode="numeric"
                value={prioridade}
                onChange={(evento) => setPrioridade(evento.target.value)}
              />
            )}
          </Campo>
        </div>
        {props.ofereceReaplicar && (
          <label className="opcao">
            <input type="checkbox" checked={reaplicar} onChange={(evento) => setReaplicar(evento.target.checked)} />
            <span>
              Reaplicar às transações antigas
              <small>Roda todas as suas regras. Categorias escolhidas à mão não mudam.</small>
            </span>
          </label>
        )}
        <MensagemDeErro>{erros.geral}</MensagemDeErro>
        <AcoesDoFormulario
          enviando={enviando}
          confirmar={regraId ? 'Salvar' : 'Criar regra'}
          cancelar={props.cancelar}
          onCancelar={onFechar}
        />
      </form>
    </Dialogo>
  )
}
