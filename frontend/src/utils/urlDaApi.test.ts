import { expect, it } from 'vitest'
import { MODO_LOCAL, problemaNaUrlDaApi } from './urlDaApi'

it('aceita só https no build de produção', () => {
  expect(problemaNaUrlDaApi('https://api.exemplo.test', 'production')).toBeUndefined()
  expect(problemaNaUrlDaApi(undefined, 'production')).toMatch(/não foi definida/)
  expect(problemaNaUrlDaApi('', 'production')).toMatch(/não foi definida/)
  for (const url of ['http://api.exemplo.test', 'http://localhost:8080', 'api.exemplo.test', 'https://']) {
    expect(problemaNaUrlDaApi(url, 'production')).toMatch(/precisa ser um endereço https/)
  }
})

it('no modo local, aceita http só para este computador', () => {
  expect(problemaNaUrlDaApi('http://localhost:8080', MODO_LOCAL)).toBeUndefined()
  expect(problemaNaUrlDaApi('http://127.0.0.1:8080/', MODO_LOCAL)).toBeUndefined()
  expect(problemaNaUrlDaApi('https://api.exemplo.test', MODO_LOCAL)).toBeUndefined()
  expect(problemaNaUrlDaApi(undefined, MODO_LOCAL)).toBeTruthy()
  expect(problemaNaUrlDaApi('http://localhost.exemplo.test', MODO_LOCAL)).toBeTruthy()
  expect(problemaNaUrlDaApi('http://localhost:8080@exemplo.test', MODO_LOCAL)).toBeTruthy()
})
