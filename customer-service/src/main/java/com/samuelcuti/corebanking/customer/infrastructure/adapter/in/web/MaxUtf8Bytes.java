package com.samuelcuti.corebanking.customer.infrastructure.adapter.in.web;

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
@Constraint(validatedBy = MaxUtf8BytesValidator.class)
@Documented
public @interface MaxUtf8Bytes {

  String message() default
      "{com.samuelcuti.corebanking.customer.infrastructure.adapter.in.web.MaxUtf8Bytes.message}";

  Class<?>[] groups() default {};

  Class<? extends Payload>[] payload() default {};

  int value();
}
