/** Modo do `npm run build:local`, o único em que o build aceita uma API sem HTTPS, e só neste computador. */
export const MODO_LOCAL = 'api-local'

/** Usada pelo vite.config.ts. Diz o que há de errado com VITE_API_URL para um build, se houver algo. */
export function problemaNaUrlDaApi(url: string | undefined, modo: string): string | undefined {
  if (!url) return 'VITE_API_URL não foi definida. Informe o endereço da API, como https://api.exemplo.test.'
  if (url.startsWith('https://') && URL.canParse(url)) return undefined
  if (modo === MODO_LOCAL && /^http:\/\/(localhost|127\.0\.0\.1)(:\d+)?\/?$/.test(url)) return undefined
  return (
    `VITE_API_URL precisa ser um endereço https:// (veio "${url}"). ` +
    'Para testar contra a API deste computador, use npm run build:local e não publique o resultado.'
  )
}
