import { afterEach, describe, expect, it, vi } from 'vitest'
import { hojeLocal } from './datas'
import { ehMes, mesAtual, mesCurto, nomeDoMes, partesDoMes, montarMes, somarMeses } from './meses'

afterEach(() => {
  vi.useRealTimers()
  vi.unstubAllEnvs()
})

describe('mês atual perto da meia-noite do último dia', () => {
  it.each([
    // São Paulo está três horas atrás do UTC.
    ['America/Sao_Paulo', '2026-12-31T23:59:59.999Z', '2026-12-31'],
    ['America/Sao_Paulo', '2027-01-01T02:59:59.999Z', '2026-12-31'],
    ['America/Sao_Paulo', '2027-01-01T03:00:00.000Z', '2027-01-01'],
    ['America/Sao_Paulo', '2028-03-01T02:59:59.999Z', '2028-02-29'],
    ['America/Sao_Paulo', '2027-03-01T02:59:59.999Z', '2027-02-28'],
    // Começo do horário de verão de 2018: a meia-noite de 4 de novembro não existiu.
    ['America/Sao_Paulo', '2018-11-01T02:59:59.999Z', '2018-10-31'],
    ['America/Noronha', '2027-01-01T02:00:00.000Z', '2027-01-01'],
    ['America/Rio_Branco', '2027-01-01T04:59:59.999Z', '2026-12-31'],
    ['Asia/Tokyo', '2026-12-31T15:00:00.000Z', '2027-01-01'],
    ['Pacific/Kiritimati', '2026-12-31T10:00:00.000Z', '2027-01-01'],
    ['Pacific/Pago_Pago', '2027-01-01T10:59:59.999Z', '2026-12-31'],
    ['UTC', '2026-12-31T23:59:59.999Z', '2026-12-31'],
  ])('em %s no instante %s deveSer o dia %s', (fuso, instante, dia) => {
    vi.stubEnv('TZ', fuso)
    // Sem isto, um ambiente que ignore a troca de fuso passaria sem testar nada.
    expect(Intl.DateTimeFormat().resolvedOptions().timeZone).toBe(fuso)
    expect(hojeLocal(new Date(instante))).toBe(dia)
    expect(mesAtual(new Date(instante))).toBe(dia.slice(0, 7))
  })

  it('deveVirarComORelogio', () => {
    vi.stubEnv('TZ', 'America/Sao_Paulo')
    vi.useFakeTimers({ toFake: ['Date'], now: new Date('2027-01-01T02:59:59Z') })
    expect(mesAtual()).toBe('2026-12')
    vi.setSystemTime(new Date('2027-01-01T03:00:00Z'))
    expect(mesAtual()).toBe('2027-01')
  })
})

it('deveIrEVoltarPorTodosOsMesesDaFaixaSemPularNenhum', () => {
  let mes: string | null = '1900-01'
  let quantos = 0
  let ultimo = ''
  while (mes !== null) {
    const { ano, mes: numero } = partesDoMes(mes)
    if (!ehMes(mes) || montarMes(ano, numero) !== mes) throw new Error(`Mês quebrado: ${mes}`)
    if (quantos > 0 && somarMeses(mes, -1) !== ultimo) throw new Error(`Volta errada de ${mes}`)
    ultimo = mes
    quantos++
    mes = somarMeses(mes, 1)
  }
  expect(ultimo).toBe('2999-12')
  expect(quantos).toBe(1100 * 12)
})

it.each([
  ['1900-01', 'janeiro de 1900', 'jan/00'],
  ['2026-05', 'maio de 2026', 'mai/26'],
  ['2999-12', 'dezembro de 2999', 'dez/99'],
])('deveEscrever %s sem depender do fuso', (mes, extenso, curto) => {
  vi.stubEnv('TZ', 'Pacific/Pago_Pago')
  expect([nomeDoMes(mes), mesCurto(mes)]).toEqual([extenso, curto])
})
