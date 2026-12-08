package com.samuelcuti.corebanking.account.domain.exception;

import java.io.Serial;
import java.util.UUID;

public final class TransactionNotFoundException extends DomainException {

  @Serial private static final long serialVersionUID = 1L;

  private static final String ERROR_CODE = "TRANSACTION_NOT_FOUND";

  public TransactionNotFoundException(UUID transactionId) {
    super(ERROR_CODE, transactionId.toString());
  }
}
