import { render, screen, waitFor } from '@testing-library/react'
import { StrictMode } from 'react'
import { expect, it, vi } from 'vitest'
import { App } from '../App'
import { iniciarSessao } from '../api/sessao'
import { ANA, simularApi, VISITANTE } from '../test/api'
import userEvent from '../test/usuario'

const titulo = (name: string) => screen.findByRole('heading', { level: 1, name })

function abrir(tela: string) {
  simularApi({
    'POST /api/auth/login': () => [200, ANA],
    'GET /api/saude': () => [200, { status: 'ok' }],
    'POST /api/auth/visitante': () => [201, VISITANTE],
  })
  window.location.hash = tela
  render(
    <StrictMode>
      <App />
    </StrictMode>,
  )
}

it('entrar com o cadastro leva o foco ao título do Painel', async () => {
  abrir('#/entrar')
  await userEvent.type(await screen.findByLabelText('E-mail'), 'ana@exemplo.com')
  await userEvent.type(screen.getByLabelText('Senha'), 'senha-ficticia{Enter}')
  const painel = await titulo('Painel')
  await waitFor(() => expect(painel).toHaveFocus())
})

it('entrar como visitante, ou voltar para a visita, também', async () => {
  vi.stubEnv('VITE_DEMO', 'true')
  abrir('#/entrar')
  await userEvent.click(await screen.findByRole('button', { name: 'Entrar como visitante' }))
  const primeiro = await titulo('Painel')
  await waitFor(() => expect(primeiro).toHaveFocus())

  await userEvent.click(screen.getByRole('link', { name: 'Criar meu cadastro' }))
  await userEvent.click(await screen.findByRole('link', { name: 'Voltar para a visita' }))
  const segundo = await titulo('Painel')
  await waitFor(() => expect(segundo).toHaveFocus())
})

// Com a sessão guardada, abrir ou recarregar a página não passa pela tela Entrar, mesmo que o endereço seja o dela.
it.each(['#/', '#/entrar', '#/nao-existe'])('recarregar em %s não mexe no foco', async (tela) => {
  iniciarSessao(ANA)
  abrir(tela)
  await titulo('Painel')
  await screen.findByRole('region', { name: 'Resumo do mês' })
  expect(document.body).toHaveFocus()
})
