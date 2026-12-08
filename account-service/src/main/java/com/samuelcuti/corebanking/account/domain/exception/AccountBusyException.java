package com.samuelcuti.corebanking.account.domain.exception;

import java.io.Serial;

public final class AccountBusyException extends DomainException {

  @Serial private static final long serialVersionUID = 1L;

  private static final String ERROR_CODE = "ACCOUNT_BUSY";

  public AccountBusyException() {
    super(ERROR_CODE);
  }
}
