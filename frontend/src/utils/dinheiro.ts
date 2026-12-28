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

/** Saldo negativo com o sinal igual em toda parte; zero não tem sinal. */
export function formatarSaldo(centavos: number): string {
  return centavos === 0 ? formatarCentavos(0) : formatarComSinal(centavos)
}

export type LeituraDeValor = { centavos: number; erro?: undefined } | { centavos?: undefined; erro: string }

/** Milhar com ponto é opcional, mas precisa estar no lugar certo; centavos só com vírgula. */
const VALOR = /^([1-9]\d{0,2}(?:\.\d{3})+|\d+)(?:,(\d{1,2}))?$/

interface OpcoesDaLeitura {
  aceitaZero?: boolean
  /** O formulário não tem a escolha entre despesa e receita. */
  semTipo?: boolean
}

/** Lê "25,90" ou "1.234,56" direto para centavos inteiros, sem passar por número decimal. */
export function lerCentavos(texto: string, { aceitaZero, semTipo }: OpcoesDaLeitura = {}): LeituraDeValor {
  const limpo = texto.replace(/^\s*R\$/i, '').trim()
  if (!limpo) return { erro: 'Informe o valor.' }
  if (/^[-−+]/.test(limpo)) {
    return { erro: semTipo ? 'Digite o valor sem sinal.' : 'Digite o valor sem sinal: escolha Despesa ou Receita.' }
  }

  const partes = VALOR.exec(limpo)
  if (!partes) return { erro: 'Use vírgula para os centavos, como 25,90 ou 1.234,56.' }

  const inteiros = (partes[1] ?? '').replaceAll('.', '').replace(/^0+/, '')
  const digitos = inteiros + (partes[2] ?? '').padEnd(2, '0')
  // O tamanho vem antes da conversão: um texto enorme perderia precisão em Number.
  if (digitos.length > String(MAXIMO_CENTAVOS).length || Number(digitos) > MAXIMO_CENTAVOS) {
    return { erro: 'O valor não pode passar de R$ 10 bilhões.' }
  }
  const centavos = Number(digitos)
  return centavos === 0 && !aceitaZero ? { erro: 'O valor precisa ser maior que zero.' } : { centavos }
}

/** Valor já gravado de volta para o campo de texto, no formato que lerCentavos entende. */
export function valorParaCampo(centavos: number): string {
  return `${Math.floor(centavos / 100)},${String(centavos % 100).padStart(2, '0')}`
}

const REAIS_ABREVIADOS = new Intl.NumberFormat('pt-BR', {
  style: 'currency',
  currency: 'BRL',
  notation: 'compact',
  maximumFractionDigits: 1,
})

/** "R$ 1,5 mil", para o eixo dos gráficos. Valores pequenos saem com centavos, para as marcas não se repetirem. */
export function abreviarCentavos(centavos: number): string {
  const pequeno = centavos !== 0 && Math.abs(centavos) < 1000
  return pequeno ? formatarCentavos(centavos) : REAIS_ABREVIADOS.format(centavos / 100)
}
