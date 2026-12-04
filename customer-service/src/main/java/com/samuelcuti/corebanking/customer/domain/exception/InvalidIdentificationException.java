package com.samuelcuti.corebanking.customer.domain.exception;

import java.io.Serial;

public final class InvalidIdentificationException extends DomainException {

  @Serial private static final long serialVersionUID = 1L;

  private static final String ERROR_CODE = "INVALID_IDENTIFICATION";

  public InvalidIdentificationException(String identification) {
    super(ERROR_CODE, identification);
  }
}
