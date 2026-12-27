import { useEffect, useState } from 'react'
import type { FiltroTransacoes } from '../api/tipos'
import { validarPeriodo } from '../utils/datas'

/** O que está nos controles. Em categoria, 'sem' é "Sem categoria"; texto vazio é "todas". */
export interface ValoresDoFiltro {
  texto: string
  de: string
  ate: string
  conta: string
  categoria: string
}

/** Pausa ao digitar, para não consultar a API a cada tecla. */
const ESPERA_MS = 350

const NADA_DIGITADO = { texto: '', de: '', ate: '' }
const VAZIO: ValoresDoFiltro = { ...NADA_DIGITADO, conta: '', categoria: '' }

export function montarFiltro(valores: ValoresDoFiltro): FiltroTransacoes {
  const { texto, de, ate, conta, categoria } = valores
  return {
    texto: texto.trim() || undefined,
    de: de || undefined,
    ate: ate || undefined,
    contaId: conta ? Number(conta) : undefined,
    categoriaId: categoria && categoria !== 'sem' ? Number(categoria) : undefined,
    semCategoria: categoria === 'sem' || undefined,
  }
}

export function useFiltroDeTransacoes() {
  const [valores, setValores] = useState(VAZIO)
  // As datas também esperam: ao digitar 2026, o campo passa por 0002, 0020 e 0202.
  const [digitados, setDigitados] = useState(NADA_DIGITADO)
  const { texto, de, ate } = valores

  useEffect(() => {
    const relogio = setTimeout(() => setDigitados({ texto, de, ate }), ESPERA_MS)
    return () => clearTimeout(relogio)
  }, [texto, de, ate])

  const filtro = montarFiltro({ ...valores, ...digitados })
  const chave = JSON.stringify(filtro)
  const [pagina, setPagina] = useState(0)
  const [chaveDaPagina, setChaveDaPagina] = useState(chave)
  const mudou = chave !== chaveDaPagina
  if (mudou) {
    setChaveDaPagina(chave)
    setPagina(0)
  }

  const erros = validarPeriodo(digitados.de, digitados.ate)
  return {
    valores,
    filtro,
    erros,
    valido: !erros.de && !erros.ate,
    quantidade: Object.values(filtro).filter((valor) => valor !== undefined).length,
    pagina: mudou ? 0 : pagina,
    setPagina,
    mudar: (mudanca: Partial<ValoresDoFiltro>) => setValores((atuais) => ({ ...atuais, ...mudanca })),
    limpar() {
      setValores(VAZIO)
      // Sem a pausa: senão sairia uma consulta com o texto e as datas antigos.
      setDigitados(NADA_DIGITADO)
    },
  }
}
