package com.samuelcuti.corebanking.customer.domain.exception;

import java.io.Serial;
import java.util.UUID;

public final class CustomerInactiveException extends DomainException {

  @Serial private static final long serialVersionUID = 1L;

  private static final String ERROR_CODE = "CUSTOMER_INACTIVE";

  public CustomerInactiveException(UUID customerId) {
    super(ERROR_CODE, customerId.toString());
  }
}
