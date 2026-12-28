package com.kelvinfv.cashflow.importacao;

import com.kelvinfv.cashflow.categorias.Categoria;

/** Uma linha comparada com o que já está gravado. A categoria é a das regras, e só existe nas novas. */
record LinhaConferida(LinhaLida linha, Situacao situacao, Categoria categoria) {
}
