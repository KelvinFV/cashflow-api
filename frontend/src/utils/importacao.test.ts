import { expect, it } from 'vitest'
import { ErroApi, ServidorDormindo } from '../api/erros'
import { comAviso, comErro, duplicada, linha, previa, PREVIA } from '../test/importacao'
import { gravacaoFicouIncerta } from './errosDaImportacao'
import { INICIAL } from './estadoDaImportacao'
import { reduzir } from './importacao'
import { explicarDiferenca, linhasMarcadas, numerosAIgnorar, somarMarcadas } from './previa'

const numeros = (gravadas: number, duplicadas = 1) => ({ gravadas, duplicadas, erros: 1, ignoradas: 0 })

it('deveExplicarSoQuandoOTotalGravadoNaoEOEsperado', () => {
  expect(explicarDiferenca(numeros(2), PREVIA, 2)).toBeUndefined()
  expect(explicarDiferenca(numeros(1, 2), PREVIA, 2)).toMatch(/2 transações, mas 1 foi gravada\..*por outra aba/)
  expect(explicarDiferenca(numeros(1), PREVIA, 2)).toMatch(/Algo mudou no CashFlow/)
  expect(explicarDiferenca(numeros(3, 0), PREVIA, 2)).toMatch(/mas 3 foram gravadas\..*passaram a valer/)
})

it('deveTratarComoIncertaSoAGravacaoSemRespostaDaApi', () => {
  expect(gravacaoFicouIncerta(new ErroApi(0, ''))).toBe(true)
  expect(gravacaoFicouIncerta(new ServidorDormindo(502, ''))).toBe(true)
  for (const status of [400, 404, 409, 413, 500, 503]) expect(gravacaoFicouIncerta(new ErroApi(status, ''))).toBe(false)
})

it('deveManterNaPreviaRefeitaSoAsMarcacoesDeLinhasAindaNovas', () => {
  const estado = { ...INICIAL, contaId: 5, previa: PREVIA, incerta: true, ignoradas: new Set([2, 3]) }
  const refeita = previa([duplicada(2), linha(3), linha(4), comErro(5)])
  const novo = reduzir(estado, { tipo: 'previaPronta', contaId: 5, previa: refeita })
  expect(novo).toMatchObject({ passo: 'previa', incerta: false })
  expect([...novo.ignoradas]).toEqual([3])
  expect(linhasMarcadas(refeita, novo.ignoradas)).toHaveLength(1)
})

it.each([null, 6])('nuncaDeveAceitarAPreviaDaConta5QuandoAEscolhidaE %s', (contaId) => {
  const estado = { ...INICIAL, contaId }
  expect(reduzir(estado, { tipo: 'previaPronta', contaId: 5, previa: PREVIA })).toBe(estado)
})

it('deveRespeitarNaPreviaRefeitaOQueJaFoiDecididoSobreAsLinhasComAviso', () => {
  const primeira = previa([linha(2), comAviso(3), comAviso(4), duplicada(5), linha(6)])
  let estado = reduzir({ ...INICIAL, contaId: 5 }, { tipo: 'previaPronta', contaId: 5, previa: primeira })
  expect([...estado.ignoradas]).toEqual([3, 4])
  estado = reduzir(estado, { tipo: 'marcar', numero: 3, gravar: true })
  // A 5 deixou de ser duplicada e a 6 ganhou aviso: sobre elas a pessoa ainda não decidiu.
  const refeita = previa([linha(2), comAviso(3), comAviso(4), comAviso(5), comAviso(6)])
  estado = reduzir(estado, { tipo: 'previaPronta', contaId: 5, previa: refeita })
  expect([...estado.ignoradas]).toEqual([4, 5, 6])
})

it('deveIgnorarNaGravacaoAsDesmarcadasEAsDuplicadas', () => {
  expect(numerosAIgnorar(PREVIA, new Set([3]))).toEqual([3, 4])
  expect(numerosAIgnorar(PREVIA, new Set())).toEqual([4])
})

it('deveSomarSoAsMarcadasEmCentavosInteiros', () => {
  const linhas = [
    linha(2, { valorCentavos: 10 }),
    linha(3, { valorCentavos: 20 }),
    linha(4, { valorCentavos: -1_000_000_000_001 }),
    linha(5, { valorCentavos: -7 }),
    duplicada(6),
    comErro(7),
  ]
  expect(somarMarcadas(previa(linhas), new Set())).toEqual({ entradas: 30, saidas: -1_000_000_000_008 })
  expect(somarMarcadas(previa(linhas), new Set([3, 4]))).toEqual({ entradas: 10, saidas: -7 })
})

it('deveExplicarADuplicadaQueDeixouDeSerDepoisDaPrevia', () => {
  // Uma desmarcada pela pessoa e uma duplicada apagada em outra aba.
  const texto = explicarDiferenca({ gravadas: 1, duplicadas: 0, erros: 1, ignoradas: 2 }, PREVIA, 1)
  expect(texto).toMatch(/^1 linha que a prévia mostrava como duplicada já não está no CashFlow e ficou de fora\./)
  expect(explicarDiferenca({ gravadas: 1, duplicadas: 1, erros: 1, ignoradas: 1 }, PREVIA, 1)).toBeUndefined()
})
