import { useState } from 'react'
import type { Importacao } from '../../hooks/useImportacao'
import { useSessao } from '../../hooks/useSessao'
import { CONTA_SUMIU } from '../../utils/errosDaImportacao'
import { Campo } from '../Campo'
import { DialogoDeConta } from '../DialogoDeConta'
import { EstadoDaConsulta, Vazio } from '../EstadoDaConsulta'
import { MensagemDeErro } from '../Mensagens'
import { ExtratosDeExemplo } from './ExtratosDeExemplo'
import { TituloDoPasso } from './TituloDoPasso'
import { ZonaDeArquivo } from './ZonaDeArquivo'

export function PassoArquivo({ importacao }: { importacao: Importacao }) {
  const { contas, estado, analisando, mudar, escolherArquivos, continuarDoArquivo } = importacao
  const { erros, contaId, contaPerdida, arquivo, analise } = estado
  const visitante = useSessao().sessao?.usuario.visitante
  const [criandoConta, setCriandoConta] = useState(false)

  return (
    <>
      <TituloDoPasso titulo="Escolha a conta e o arquivo">
        O CSV é uma lista de transações em texto, que quase todo banco deixa baixar. Nada é gravado antes de você conferir.
      </TituloDoPasso>
      {visitante && <ExtratosDeExemplo />}
      <EstadoDaConsulta consulta={contas}>
        {(lista) =>
          lista.length === 0 ? (
            <Vazio titulo="Comece criando uma conta">
              <p>As transações do extrato entram em uma conta: a do banco ou a do cartão.</p>
              <button type="button" className="botao botao-primario" onClick={() => setCriandoConta(true)}>
                Criar conta
              </button>
            </Vazio>
          ) : (
            <form
              className="passo-formulario"
              noValidate
              onSubmit={(evento) => {
                evento.preventDefault()
                continuarDoArquivo()
              }}
            >
              <Campo rotulo="Conta deste extrato" erro={erros.campos.contaId ?? (contaPerdida ? CONTA_SUMIU : undefined)}>
                {(atributos) => (
                  <select
                    {...atributos}
                    value={contaId ?? ''}
                    onChange={(evento) =>
                      mudar({ tipo: 'escolherConta', contaId: evento.target.value ? Number(evento.target.value) : null })
                    }
                  >
                    <option value="">Escolha a conta</option>
                    {lista.map(({ id, nome }) => (
                      <option key={id} value={id}>
                        {nome}
                      </option>
                    ))}
                  </select>
                )}
              </Campo>
              <ZonaDeArquivo
                dica={
                  visitante
                    ? 'Escolha um dos arquivos de exemplo que você baixou.'
                    : 'Procure no site ou no aplicativo do banco a opção de exportar o extrato em CSV. O máximo é 1 MB.'
                }
                nome={arquivo?.name}
                lendo={analisando}
                erro={erros.campos.arquivo}
                onEscolher={escolherArquivos}
              />
              <MensagemDeErro>{erros.geral}</MensagemDeErro>
              <div className="passo-acoes">
                <button type="submit" className="botao botao-primario" aria-disabled={analisando}>
                  {analisando ? 'Lendo o arquivo…' : arquivo && !analise ? 'Tentar de novo' : 'Continuar'}
                </button>
              </div>
            </form>
          )
        }
      </EstadoDaConsulta>
      {criandoConta && (
        <DialogoDeConta onFechar={() => setCriandoConta(false)} onConcluido={() => setCriandoConta(false)} />
      )}
    </>
  )
}
