package com.kelvinfv.cashflow.comum;

import java.time.DateTimeException;
import java.time.YearMonth;
import org.springframework.boot.jackson.JacksonComponent;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;

/** Meses no JSON só como texto "aaaa-mm", pelo mesmo motivo de DataIso. */
@JacksonComponent
public class MesIso extends ValueDeserializer<YearMonth> {

    @Override
    public YearMonth deserialize(JsonParser leitor, DeserializationContext contexto) {
        if (!leitor.hasToken(JsonToken.VALUE_STRING)) {
            return (YearMonth) contexto.handleUnexpectedToken(YearMonth.class, leitor);
        }
        String texto = leitor.getString();
        try {
            return YearMonth.parse(texto);
        } catch (DateTimeException erro) {
            return (YearMonth) contexto.handleWeirdStringValue(YearMonth.class, texto, "mês inválido");
        }
    }
}
