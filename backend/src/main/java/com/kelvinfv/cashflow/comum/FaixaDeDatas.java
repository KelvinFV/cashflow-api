package com.kelvinfv.cashflow.comum;

import java.time.LocalDate;

/** Datas fora desta faixa são erro de digitação, e as muito distantes nem cabem no DATE do PostgreSQL. */
public final class FaixaDeDatas {

    public static final LocalDate MINIMA = LocalDate.of(1900, 1, 1);
    public static final LocalDate MAXIMA = LocalDate.of(2999, 12, 31);

    public static final String DATA_FORA_DA_FAIXA = "A data precisa ficar entre 1900 e 2999.";
    public static final String MES_FORA_DA_FAIXA = "O mês precisa ficar entre 1900-01 e 2999-12.";

    private FaixaDeDatas() {
    }

    public static boolean dataPermitida(LocalDate data) {
        return !data.isBefore(MINIMA) && !data.isAfter(MAXIMA);
    }
}
