import { expect, it } from 'vitest'
import { limitar } from './textos'

it('não deixa meio emoji quando o corte cai no meio dele', () => {
  expect(limitar('abc😀', 4)).toBe('abc')
  expect(limitar('abc😀', 5)).toBe('abc😀')
  expect(limitar('abc😀def', 5)).toBe('abc😀')
})

it('corta no limite e mantém o texto que já cabe', () => {
  expect(limitar('a'.repeat(201), 200)).toHaveLength(200)
  expect(limitar('ação', 200)).toBe('ação')
})
