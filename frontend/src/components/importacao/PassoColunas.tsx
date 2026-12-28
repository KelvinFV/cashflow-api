import { useState } from 'react'
import { perfis } from '../../api/recursos'
import type { AnaliseCsv, LayoutCsv, Perfil } from '../../api/tipos'
import type { Importacao } from '../../hooks/useImportacao'
import { conferirLayout, maioriaPositiva, type RascunhoDeLayout } from '../../utils/layoutCsv'
import { DialogoDeExclusao } from '../DialogoDeExclusao'
import { MensagemDeErro } from '../Mensagens'
import { AvisosDaAnalise } from './AvisosDaAnalise'
import { CamposDoValor } from './CamposDoValor'
import { DialogoDePerfil } from './DialogoDePerfil'
import { OpcoesTecnicas } from './OpcoesTecnicas'
import { PerfisDeImportacao } from './PerfisDeImportacao'
import { ReleituraDoArquivo } from './ReleituraDoArquivo'
import { SeletorDeColuna } from './SeletorDeColuna'
import { TabelaDaAmostra } from './TabelaDaAmostra'
import { TituloDoPasso } from './TituloDoPasso'

interface Props {
  importacao: Importacao
  analise: AnaliseCsv
  rascunho: RascunhoDeLayout
}

type Aberto = { acao: 'salvar'; layout: LayoutCsv; perfil?: Perfil } | { acao: 'apagar'; perfil: Perfil }

export function PassoColunas({ importacao, analise, rascunho }: Props) {
  const { estado, contas, releitura, prevendo, mudar, mudarLayout, pedirPrevia } = importacao
  const { erros, arquivo, contaId, perfilId, avisoDoPerfil } = estado
  const { colunas } = analise
  const { enviando: relendo, pedido } = releitura
  const [aberto, setAberto] = useState<Aberto>()
  const fechar = () => setAberto(undefined)

  const ehCartao = contas.data?.find(({ id }) => id === contaId)?.tipo === 'CARTAO'
  const semInverter = !rascunho.duasColunas && !rascunho.inverterSinal
  const pareceInvertido =
    ehCartao && semInverter && rascunho.colunaValor !== null && maioriaPositiva(analise.amostra, rascunho.colunaValor)

  /** Só segue com um layout completo; senão, mostra o que falta ao lado de cada campo. */
  function comLayout(seguir: (layout: LayoutCsv) => void) {
    const { layout, erros: campos } = conferirLayout(rascunho, colunas.length)
    if (layout) seguir(layout)
    else mudar({ tipo: 'mostrarErros', campos })
  }

  return (
    <>
      <TituloDoPasso titulo="Diga o que é cada coluna">
        Este é o começo de <strong>{arquivo?.name}</strong>. Já marcamos o que reconhecemos: confira e ajuste se precisar.
      </TituloDoPasso>
      <PerfisDeImportacao
        perfilId={(relendo && pedido?.perfil?.id) || perfilId}
        aviso={avisoDoPerfil}
        sinalInvertido={!relendo && !rascunho.duasColunas && rascunho.inverterSinal}
        travado={relendo}
        onAplicar={importacao.aplicarPerfil}
        onSalvar={(perfil) => comLayout((layout) => setAberto({ acao: 'salvar', layout, perfil }))}
        onApagar={(perfil) => setAberto({ acao: 'apagar', perfil })}
      />
      {pedido?.perfil && <ReleituraDoArquivo releitura={releitura} />}
      <AvisosDaAnalise avisos={analise.avisos} />
      <TabelaDaAmostra analise={analise} rascunho={rascunho} relendo={relendo} />
      <form
        className="passo-formulario"
        noValidate
        onSubmit={(evento) => {
          evento.preventDefault()
          if (!prevendo && !relendo) comLayout(pedirPrevia)
        }}
      >
        <div className="campos-lado-a-lado">
          <SeletorDeColuna
            campo="colunaData"
            valor={rascunho.colunaData}
            colunas={colunas}
            erro={erros.campos['layout.colunaData']}
            travado={relendo}
            onMudar={(coluna) => mudarLayout({ colunaData: coluna })}
          />
          <SeletorDeColuna
            campo="colunaDescricao"
            valor={rascunho.colunaDescricao}
            colunas={colunas}
            erro={erros.campos['layout.colunaDescricao']}
            travado={relendo}
            onMudar={(coluna) => mudarLayout({ colunaDescricao: coluna })}
          />
        </div>
        <CamposDoValor
          rascunho={rascunho}
          colunas={colunas}
          erros={erros.campos}
          travado={relendo}
          pareceInvertido={pareceInvertido}
          onMudar={mudarLayout}
        />
        <OpcoesTecnicas
          rascunho={rascunho}
          erros={erros.campos}
          umaColunaSo={colunas.length < 2}
          relendo={relendo ? pedido?.leitura : undefined}
          onMudarSeparador={importacao.mudarSeparador}
          onMudarCabecalho={importacao.mudarCabecalho}
          onMudarDecimal={(decimal) => mudarLayout({ decimal })}
        />
        {!pedido?.perfil && <ReleituraDoArquivo releitura={releitura} />}
        <MensagemDeErro>{erros.geral}</MensagemDeErro>
        <div className="passo-acoes">
          <button type="button" className="botao" onClick={() => mudar({ tipo: 'irPara', passo: 'arquivo' })}>
            Voltar
          </button>
          <button type="submit" className="botao botao-primario" aria-disabled={prevendo || relendo}>
            {prevendo ? 'Conferindo…' : 'Ver a prévia'}
          </button>
        </div>
      </form>

      {aberto?.acao === 'salvar' && (
        <DialogoDePerfil
          layout={aberto.layout}
          colunas={colunas}
          perfil={aberto.perfil}
          onFechar={fechar}
          onConcluido={(perfil) => {
            fechar()
            // Só muda o perfil escolhido; as colunas são as mesmas, e a prévia continua valendo.
            mudar({ tipo: 'perfilSalvo', perfil })
          }}
          onErroNoLayout={(campos) => {
            fechar()
            mudar({ tipo: 'mostrarErros', campos })
          }}
        />
      )}
      {aberto?.acao === 'apagar' && (
        <DialogoDeExclusao
          titulo="Apagar perfil"
          excluir={() => perfis.excluir(aberto.perfil.id)}
          invalida={['perfis']}
          onFechar={fechar}
          onConcluido={() => {
            fechar()
            mudar({ tipo: 'perfilApagado' })
          }}
        >
          <p>
            Apagar o perfil <strong>{aberto.perfil.nome}</strong>? As transações já importadas não mudam.
          </p>
        </DialogoDeExclusao>
      )}
    </>
  )
}
