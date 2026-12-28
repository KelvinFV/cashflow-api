import { execFile } from 'node:child_process'
import { resolve } from 'node:path'
import { promisify } from 'node:util'
import { expect, it } from 'vitest'

/** Confere um arquivo imaginário em src/, com a configuração do código do navegador. Nada é gravado. */
const ROTEIRO = `
  import ts from 'typescript'
  const { config } = ts.readConfigFile('tsconfig.app.json', ts.sys.readFile)
  const { fileNames, options } = ts.parseJsonConfigFileContent(config, ts.sys, process.cwd())
  const sonda = ts.sys.resolvePath('src/sonda.ts').replaceAll('\\\\', '/')
  const codigo = 'export const a = process.env\\nexport const b = Buffer.from("")\\nexport const c = document.title\\n'
  const host = ts.createCompilerHost(options)
  const { getSourceFile, fileExists } = host
  host.fileExists = (nome) => nome === sonda || fileExists(nome)
  host.getSourceFile = (nome, ...resto) =>
    nome === sonda ? ts.createSourceFile(nome, codigo, options.target) : getSourceFile(nome, ...resto)
  const programa = ts.createProgram([...fileNames, sonda], options, host)
  const erros = programa.getSemanticDiagnostics(programa.getSourceFile(sonda))
  process.stdout.write(JSON.stringify(erros.map(({ messageText }) => ts.flattenDiagnosticMessageText(messageText, ' '))))
`

it('process e Buffer não existem para o código do navegador', async () => {
  const { stdout } = await promisify(execFile)(process.execPath, ['--input-type=module', '-e', ROTEIRO], {
    cwd: resolve(import.meta.dirname, '..'),
    timeout: 50_000,
  })
  const erros = JSON.parse(stdout) as string[]
  expect(erros).toHaveLength(2)
  expect(erros[0]).toContain("'process'")
  expect(erros[1]).toContain("'Buffer'")
}, 60_000)
