import type { Categoria } from '../api/tipos'

/** Inclui a categoria já gravada, para ela não sumir do seletor se a lista estiver desatualizada. */
export function opcoesDeCategoria(categorias: Categoria[], atual?: Categoria | null): Categoria[] {
  return atual && !categorias.some(({ id }) => id === atual.id) ? [...categorias, atual] : categorias
}

/** Nulo se a categoria não é mais uma opção, como a apagada em outra aba. */
export function seExistir(categoriaId: number | null, opcoes: Categoria[]): number | null {
  return opcoes.some(({ id }) => id === categoriaId) ? categoriaId : null
}
