package com.kelvinfv.cashflow.comum;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.time.YearMonth;

/** Mês dentro da mesma faixa de anos das transações. O nulo passa: quem o recusa é o @NotNull. */
@Target(ElementType.FIELD)
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = MesPermitido.Validador.class)
public @interface MesPermitido {

    YearMonth MINIMO = YearMonth.from(FaixaDeDatas.MINIMA);
    YearMonth MAXIMO = YearMonth.from(FaixaDeDatas.MAXIMA);

    String message() default FaixaDeDatas.MES_FORA_DA_FAIXA;

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};

    class Validador implements ConstraintValidator<MesPermitido, YearMonth> {

        @Override
        public boolean isValid(YearMonth mes, ConstraintValidatorContext contexto) {
            return mes == null || !mes.isBefore(MINIMO) && !mes.isAfter(MAXIMO);
        }
    }
}
