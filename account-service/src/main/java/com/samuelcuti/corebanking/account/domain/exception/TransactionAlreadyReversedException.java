package com.samuelcuti.corebanking.account.domain.exception;

import java.io.Serial;
import java.util.UUID;

public final class TransactionAlreadyReversedException extends DomainException {

  @Serial private static final long serialVersionUID = 1L;

  private static final String ERROR_CODE = "TRANSACTION_ALREADY_REVERSED";

  public TransactionAlreadyReversedException(UUID transactionId) {
    super(ERROR_CODE, transactionId.toString());
  }
}
