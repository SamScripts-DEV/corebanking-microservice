package com.samuelcuti.corebanking.account.domain.exception;

import java.io.Serial;

public final class AccountNotFoundException extends DomainException {

  @Serial private static final long serialVersionUID = 1L;

  private static final String ERROR_CODE = "ACCOUNT_NOT_FOUND";

  public AccountNotFoundException(String accountNumber) {
    super(ERROR_CODE, accountNumber);
  }
}
