import { expect, it } from 'vitest'
import { ErroApi } from '../api/erros'
import { camposVazios, separarErros } from './formularios'

it('põe o erro de um campo desconhecido na mensagem geral, sem perder os outros', () => {
  const erro = new ErroApi(400, 'Um ou mais campos são inválidos.', [
    { campo: 'nome', mensagem: 'Nome longo demais.' },
    { campo: 'moeda', mensagem: 'Moeda inválida.' },
    { campo: 'nome', mensagem: 'Nome com caractere proibido.' },
  ])
  expect(separarErros(erro, ['nome'])).toEqual({
    campos: { nome: 'Nome longo demais. Nome com caractere proibido.' },
    geral: 'Moeda inválida.',
  })
})

it('usa o detalhe da API quando não há erros por campo e uma frase padrão no erro inesperado', () => {
  expect(separarErros(new ErroApi(409, 'Conta em uso.'), ['nome'])).toEqual({ campos: {}, geral: 'Conta em uso.' })
  expect(separarErros(new TypeError('x is undefined'), ['nome'])).toEqual({
    campos: {},
    geral: 'Algo deu errado. Tente de novo.',
  })
})

it('considera vazio o campo só com espaços', () => {
  expect(camposVazios({ nome: ['  ', 'Informe o nome.'], email: ['a', 'Informe o e-mail.'] })).toEqual({
    nome: 'Informe o nome.',
  })
})
