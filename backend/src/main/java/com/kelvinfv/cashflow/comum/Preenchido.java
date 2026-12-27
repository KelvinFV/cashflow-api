package com.kelvinfv.cashflow.comum;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Como @NotBlank, mas também recusa texto que fica vazio depois de normalizado (ex.: só um acento solto ou só invisíveis). */
@Target(ElementType.FIELD)
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = Preenchido.Validador.class)
public @interface Preenchido {

    String message() default "Campo obrigatório.";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};

    class Validador implements ConstraintValidator<Preenchido, String> {

        /** Maior que qualquer @Size em uso. Normalizar custa caro em textos enormes, e o @Size já recusa esses. */
        private static final int MAXIMO_A_NORMALIZAR = 1000;

        @Override
        public boolean isValid(String valor, ConstraintValidatorContext contexto) {
            return valor != null && (valor.length() > MAXIMO_A_NORMALIZAR
                    || !Textos.aparar(Textos.normalizar(valor)).isEmpty());
        }
    }
}
