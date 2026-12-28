import { useState, type DragEvent } from 'react'
import { Campo } from '../Campo'

interface Props {
  nome?: string
  lendo: boolean
  erro?: string
  onEscolher: (arquivos: File[]) => void
}

export function ZonaDeArquivo({ nome, lendo, erro, onEscolher }: Props) {
  const [arrastando, setArrastando] = useState(false)

  function soltar(evento: DragEvent) {
    evento.preventDefault()
    setArrastando(false)
    onEscolher([...evento.dataTransfer.files])
  }

  return (
    <Campo
      rotulo="Arquivo do extrato"
      dica="Procure no site ou no aplicativo do banco a opção de exportar o extrato em CSV. O máximo é 1 MB."
      erro={erro}
    >
      {(atributos) => (
        <div
          className={`zona-de-arquivo ${arrastando ? 'zona-de-arquivo-ativa' : ''}`}
          onDragOver={(evento) => {
            evento.preventDefault()
            setArrastando(true)
          }}
          onDragLeave={(evento) => {
            if (!evento.currentTarget.contains(evento.relatedTarget as Node | null)) setArrastando(false)
          }}
          onDrop={soltar}
        >
          <input
            {...atributos}
            type="file"
            accept=".csv,.txt,text/csv"
            className="so-leitor"
            onChange={(evento) => {
              const arquivos = [...(evento.target.files ?? [])]
              // Sem limpar, escolher o mesmo arquivo depois de corrigi-lo não avisaria a tela.
              evento.target.value = ''
              onEscolher(arquivos)
            }}
          />
          {nome && (
            <p className="zona-de-arquivo-nome">
              {lendo ? 'Lendo ' : ''}
              <strong>{nome}</strong>
              {lendo && '…'}
            </p>
          )}
          <label htmlFor={atributos.id} className="botao">
            {nome ? 'Trocar arquivo' : 'Escolher arquivo'}
          </label>
          <span className="zona-de-arquivo-dica">ou arraste para cá</span>
        </div>
      )}
    </Campo>
  )
}
