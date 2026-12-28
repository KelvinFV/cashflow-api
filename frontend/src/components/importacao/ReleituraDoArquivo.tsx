import type { Importacao } from '../../hooks/useImportacao'

/** Fica perto do controle que pediu a releitura. O leitor de tela ouve a espera pelo anúncio da página. */
export function ReleituraDoArquivo({ releitura }: { releitura: Importacao['releitura'] }) {
  const { enviando, falha, tentarDeNovo } = releitura
  if (enviando) return <p className="relendo">Relendo o arquivo…</p>
  if (!falha) return null
  return (
    <div role="alert" className="mensagem mensagem-erro falha">
      <p>Não deu para reler o arquivo, e tudo continua como estava. {falha}</p>
      <button
        type="button"
        className="botao"
        onClick={() => {
          // O botão some durante a espera; o foco vai para a tabela que será atualizada.
          document.getElementById('comeco-do-arquivo')?.focus()
          tentarDeNovo()
        }}
      >
        Tentar de novo
      </button>
    </div>
  )
}
