package com.kelvinfv.cashflow.comum;

import java.time.DateTimeException;
import java.time.LocalDate;
import org.springframework.boot.jackson.JacksonComponent;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;

/**
 * Datas no JSON só como texto "aaaa-mm-dd". O padrão do Jackson também aceita número (dias desde 1970), lista e
 * data com hora, e gravaria um dia que o cliente não pediu.
 */
@JacksonComponent
public class DataIso extends ValueDeserializer<LocalDate> {

    @Override
    public LocalDate deserialize(JsonParser leitor, DeserializationContext contexto) {
        if (!leitor.hasToken(JsonToken.VALUE_STRING)) {
            return (LocalDate) contexto.handleUnexpectedToken(LocalDate.class, leitor);
        }
        String texto = leitor.getString();
        try {
            return LocalDate.parse(texto);
        } catch (DateTimeException erro) {
            return (LocalDate) contexto.handleWeirdStringValue(LocalDate.class, texto, "data inválida");
        }
    }
}
