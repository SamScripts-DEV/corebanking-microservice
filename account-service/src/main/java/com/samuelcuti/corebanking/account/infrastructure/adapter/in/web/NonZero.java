package com.samuelcuti.corebanking.account.infrastructure.adapter.in.web;

import static java.lang.annotation.ElementType.ANNOTATION_TYPE;
import static java.lang.annotation.ElementType.FIELD;
import static java.lang.annotation.ElementType.METHOD;
import static java.lang.annotation.ElementType.PARAMETER;
import static java.lang.annotation.ElementType.TYPE_USE;
import static java.lang.annotation.RetentionPolicy.RUNTIME;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.Retention;
import java.lang.annotation.Target;

@Target({FIELD, METHOD, PARAMETER, ANNOTATION_TYPE, TYPE_USE})
@Retention(RUNTIME)
@Constraint(validatedBy = NonZeroValidator.class)
@Documented
public @interface NonZero {

  String message() default
      "{com.samuelcuti.corebanking.account.infrastructure.adapter.in.web.NonZero.message}";

  Class<?>[] groups() default {};

  Class<? extends Payload>[] payload() default {};
}
