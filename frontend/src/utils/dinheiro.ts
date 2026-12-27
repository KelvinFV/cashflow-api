/** Mesmo teto da API: R$ 10 bilhões. */
const MAXIMO_CENTAVOS = 1_000_000_000_000

const REAIS = new Intl.NumberFormat('pt-BR', { style: 'currency', currency: 'BRL' })
const REAIS_COM_SINAL = new Intl.NumberFormat('pt-BR', { style: 'currency', currency: 'BRL', signDisplay: 'always' })

/** A divisão por 100 é só para exibir: as contas são sempre feitas em centavos. */
export function formatarCentavos(centavos: number): string {
  return REAIS.format(centavos / 100)
}

/** Com + ou − na frente, para a cor não ser a única diferença entre receita e despesa. */
export function formatarComSinal(centavos: number): string {
  return REAIS_COM_SINAL.format(centavos / 100).replace('-', '−')
}

export type LeituraDeValor = { centavos: number; erro?: undefined } | { centavos?: undefined; erro: string }

/** Milhar com ponto é opcional, mas precisa estar no lugar certo; centavos só com vírgula. */
const VALOR = /^([1-9]\d{0,2}(?:\.\d{3})+|\d+)(?:,(\d{1,2}))?$/

/** Lê "25,90" ou "1.234,56" direto para centavos inteiros, sem passar por número decimal. */
export function lerCentavos(texto: string): LeituraDeValor {
  const limpo = texto.replace(/^\s*R\$/i, '').trim()
  if (!limpo) return { erro: 'Informe o valor.' }
  if (/^[-−+]/.test(limpo)) return { erro: 'Digite o valor sem sinal: escolha Despesa ou Receita.' }

  const partes = VALOR.exec(limpo)
  if (!partes) return { erro: 'Use vírgula para os centavos, como 25,90 ou 1.234,56.' }

  const inteiros = (partes[1] ?? '').replaceAll('.', '').replace(/^0+/, '')
  const digitos = inteiros + (partes[2] ?? '').padEnd(2, '0')
  // O tamanho vem antes da conversão: um texto enorme perderia precisão em Number.
  if (digitos.length > String(MAXIMO_CENTAVOS).length || Number(digitos) > MAXIMO_CENTAVOS) {
    return { erro: 'O valor não pode passar de R$ 10 bilhões.' }
  }
  const centavos = Number(digitos)
  return centavos === 0 ? { erro: 'O valor precisa ser maior que zero.' } : { centavos }
}
