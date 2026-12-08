package com.samuelcuti.corebanking.account.domain.exception;

import java.io.Serial;

public final class InsufficientFundsException extends DomainException {

  @Serial private static final long serialVersionUID = 1L;

  private static final String ERROR_CODE = "INSUFFICIENT_FUNDS";

  public InsufficientFundsException() {
    super(ERROR_CODE);
  }
}
