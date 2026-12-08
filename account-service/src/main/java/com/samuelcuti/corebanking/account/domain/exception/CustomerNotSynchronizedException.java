package com.samuelcuti.corebanking.account.domain.exception;

import java.io.Serial;
import java.util.UUID;

public final class CustomerNotSynchronizedException extends DomainException {

  @Serial private static final long serialVersionUID = 1L;

  private static final String ERROR_CODE = "CUSTOMER_NOT_SYNCHRONIZED";

  public CustomerNotSynchronizedException(UUID customerId) {
    super(ERROR_CODE, customerId.toString());
  }
}
