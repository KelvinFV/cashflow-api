import { readFileSync } from 'node:fs'
import { resolve } from 'node:path'
import { expect, it } from 'vitest'

it('sem VITE_API_URL, o aviso do workflow diz tudo o que falta configurar', () => {
  const workflow = readFileSync(resolve(import.meta.dirname, '../../.github/workflows/pages.yml'), 'utf8')
  const mensagem = /mensagem='([^']+)'/.exec(workflow)?.[1]
  expect(mensagem).toContain('Settings > Secrets and variables > Actions > Variables')
  expect(mensagem).toMatch(/Settings > Pages.*"GitHub Actions"/)
})
