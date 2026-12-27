import { useState, type FormEvent } from 'react'
import { transacoes } from '../api/recursos'
import type { Categoria, Conta, Transacao } from '../api/tipos'
import { useAcao } from '../hooks/useAcao'
import { useErrosDeFormulario } from '../hooks/useErrosDeFormulario'
import { seExistir } from '../utils/categorias'
import { DATA_MAXIMA, DATA_MINIMA, FORA_DA_FAIXA, foraDaFaixa, hojeLocal } from '../utils/datas'
import { lerCentavos } from '../utils/dinheiro'
import { camposVazios } from '../utils/formularios'
import { AcoesDoFormulario } from './AcoesDoFormulario'
import { Campo } from './Campo'
import { Dialogo } from './Dialogo'
import { MensagemDeErro } from './Mensagens'
import { SeletorDeCategoria } from './SeletorDeCategoria'

const CAMPOS = ['valorCentavos', 'data', 'descricao', 'contaId', 'categoriaId']

interface Props {
  contas: Conta[]
  categorias: Categoria[]
  onFechar: () => void
  onConcluido: (transacao: Transacao) => void
}

export function DialogoDeLancamento({ contas, categorias, onFechar, onConcluido }: Props) {
  const [tipo, setTipo] = useState<'despesa' | 'receita'>('despesa')
  const [valor, setValor] = useState('')
  const [data, setData] = useState(() => hojeLocal())
  const [descricao, setDescricao] = useState('')
  const [contaEscolhida, setContaEscolhida] = useState(() => (contas.length === 1 ? String(contas[0]?.id) : ''))
  const [categoriaEscolhida, setCategoriaEscolhida] = useState<number | null>(null)
  // O que foi apagado em outra aba deixa de valer quando as listas recarregam.
  const contaId = contas.some(({ id }) => String(id) === contaEscolhida) ? contaEscolhida : ''
  const categoriaId = seExistir(categoriaEscolhida, categorias)
  const { erros, formularioRef, conferir, mostrarErroDaApi } = useErrosDeFormulario(CAMPOS)
  const { executar, enviando } = useAcao({
    enviar: transacoes.criar,
    invalida: ['transacoes'],
    confereNaFalha: ['contas', 'categorias'],
    aoConcluir: onConcluido,
    aoFalhar: mostrarErroDaApi,
  })

  function enviar(evento: FormEvent) {
    evento.preventDefault()
    const problemas = camposVazios({
      descricao: [descricao, 'Informe a descrição.'],
      data: [data, 'Informe a data.'],
      contaId: [contaId, 'Informe a conta.'],
    })
    if (foraDaFaixa(data)) problemas.data = FORA_DA_FAIXA
    const lido = lerCentavos(valor)
    if (lido.erro !== undefined) problemas.valorCentavos = lido.erro
    if (!conferir(problemas) || lido.centavos === undefined) return

    executar({
      contaId: Number(contaId),
      data,
      descricao,
      valorCentavos: tipo === 'despesa' ? -lido.centavos : lido.centavos,
      categoriaId,
    })
  }

  return (
    <Dialogo titulo="Lançar transação" ocupado={enviando} onFechar={onFechar}>
      <form ref={formularioRef} onSubmit={enviar} noValidate>
        <fieldset className="tipo">
          <legend>Tipo</legend>
          <label>
            <input type="radio" name="tipo" checked={tipo === 'despesa'} onChange={() => setTipo('despesa')} />
            <span>Despesa</span>
          </label>
          <label>
            <input type="radio" name="tipo" checked={tipo === 'receita'} onChange={() => setTipo('receita')} />
            <span>Receita</span>
          </label>
        </fieldset>
        <div className="campos-lado-a-lado">
          <Campo rotulo="Valor em reais" erro={erros.campos.valorCentavos}>
            {(atributos) => (
              <input
                {...atributos}
                className="campo-valor"
                inputMode="decimal"
                autoComplete="off"
                placeholder="0,00"
                value={valor}
                onChange={(evento) => setValor(evento.target.value)}
              />
            )}
          </Campo>
          <Campo rotulo="Data" erro={erros.campos.data}>
            {(atributos) => (
              <input
                {...atributos}
                type="date"
                min={DATA_MINIMA}
                max={DATA_MAXIMA}
                value={data}
                onChange={(evento) => setData(evento.target.value)}
              />
            )}
          </Campo>
        </div>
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
        <div className="campos-lado-a-lado">
          <Campo rotulo="Conta" erro={erros.campos.contaId}>
            {(atributos) => (
              <select {...atributos} value={contaId} onChange={(evento) => setContaEscolhida(evento.target.value)}>
                <option value="">Escolha a conta</option>
                {contas.map(({ id, nome }) => (
                  <option key={id} value={id}>
                    {nome}
                  </option>
                ))}
              </select>
            )}
          </Campo>
          <Campo rotulo="Categoria" erro={erros.campos.categoriaId}>
            {(atributos) => (
              <SeletorDeCategoria
                {...atributos}
                opcoes={categorias}
                valor={categoriaId}
                onMudar={setCategoriaEscolhida}
                opcaoVazia="Automática, pelas regras"
              />
            )}
          </Campo>
        </div>
        <MensagemDeErro>{erros.geral}</MensagemDeErro>
        <AcoesDoFormulario enviando={enviando} confirmar="Lançar" onCancelar={onFechar} />
      </form>
    </Dialogo>
  )
}
