import type { Passo } from '../../utils/estadoDaImportacao'

const ETAPAS: { passo: Passo; nome: string }[] = [
  { passo: 'arquivo', nome: 'Arquivo' },
  { passo: 'colunas', nome: 'Colunas' },
  { passo: 'previa', nome: 'Prévia' },
  { passo: 'resultado', nome: 'Pronto' },
]

export function EtapasDaImportacao({ atual }: { atual: Passo }) {
  return (
    <ol className="etapas" aria-label="Etapas da importação">
      {ETAPAS.map(({ passo, nome }) => (
        <li key={passo} aria-current={passo === atual ? 'step' : undefined}>
          {nome}
        </li>
      ))}
    </ol>
  )
}
