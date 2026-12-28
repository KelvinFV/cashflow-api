/** O site publicado liga a demonstração no build. Sem a variável, a entrada de visitante não existe. */
export function demoLigada(): boolean {
  return import.meta.env.VITE_DEMO === 'true'
}
