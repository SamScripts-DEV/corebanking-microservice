package com.samuelcuti.corebanking.account.domain.exception;

import java.io.Serial;

public final class AccountAlreadyExistsException extends DomainException {

  @Serial private static final long serialVersionUID = 1L;

  private static final String ERROR_CODE = "ACCOUNT_ALREADY_EXISTS";

  public AccountAlreadyExistsException(String accountNumber) {
    super(ERROR_CODE, accountNumber);
  }
}
