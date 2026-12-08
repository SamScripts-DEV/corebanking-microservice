package com.samuelcuti.corebanking.account.domain.exception;

import java.io.Serial;

public final class InitialBalanceLockedException extends DomainException {

  @Serial private static final long serialVersionUID = 1L;

  private static final String ERROR_CODE = "INITIAL_BALANCE_LOCKED";

  public InitialBalanceLockedException(String accountNumber) {
    super(ERROR_CODE, accountNumber);
  }
}
