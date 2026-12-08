package com.samuelcuti.corebanking.account.infrastructure.adapter.in.web;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.math.BigDecimal;

public final class NonZeroValidator implements ConstraintValidator<NonZero, BigDecimal> {

  @Override
  public boolean isValid(BigDecimal value, ConstraintValidatorContext context) {
    return value == null || value.signum() != 0;
  }
}
