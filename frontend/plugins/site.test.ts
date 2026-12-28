import { readdirSync } from 'node:fs'
import { resolve } from 'node:path'
import { expect, it } from 'vitest'
import { EXTRATOS_DE_EXEMPLO } from '../src/utils/exemplos'
import { montarPolitica } from './site'

it('oferece todos os arquivos de samples/, com o nome exato, que no Linux diferencia maiúsculas', () => {
  const naPasta = readdirSync(resolve(import.meta.dirname, '../../samples')).filter((nome) => nome.endsWith('.csv'))
  expect(EXTRATOS_DE_EXEMPLO.map(({ arquivo }) => arquivo).sort()).toEqual(naPasta.sort())
})

it('só libera conexões com o próprio site e com a origem da API', () => {
  expect(montarPolitica('https://api.exemplo.test/base/')).toContain("connect-src 'self' https://api.exemplo.test;")
})
