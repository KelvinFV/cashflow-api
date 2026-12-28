/** Pasta do repositório e do site publicado. */
export const PASTA_DOS_EXEMPLOS = 'samples'

/** O build publica exatamente estes arquivos, e falha se o nome mudar na pasta. */
export const EXTRATOS_DE_EXEMPLO = [
  { arquivo: 'banco-aurora.csv', descricao: 'Extrato de conta corrente, com uma linha errada de propósito.' },
  { arquivo: 'banco-aurora-sobreposto.csv', descricao: 'Repete parte do primeiro. Importe depois dele, na mesma conta.' },
  { arquivo: 'cartao-horizonte.csv', descricao: 'Fatura de cartão. Marque "Inverter o sinal" ao conferir as colunas.' },
]
