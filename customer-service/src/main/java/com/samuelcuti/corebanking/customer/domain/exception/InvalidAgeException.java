package com.samuelcuti.corebanking.customer.domain.exception;

import java.io.Serial;

public final class InvalidAgeException extends DomainException {

  @Serial private static final long serialVersionUID = 1L;

  private static final String ERROR_CODE = "INVALID_AGE";

  public InvalidAgeException(int age) {
    super(ERROR_CODE, String.valueOf(age));
  }
}
