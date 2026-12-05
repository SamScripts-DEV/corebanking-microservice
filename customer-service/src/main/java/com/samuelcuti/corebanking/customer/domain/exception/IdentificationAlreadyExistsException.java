package com.samuelcuti.corebanking.customer.domain.exception;

import com.samuelcuti.corebanking.customer.domain.model.Identification;
import java.io.Serial;

public final class IdentificationAlreadyExistsException extends DomainException {

  @Serial private static final long serialVersionUID = 1L;

  private static final String ERROR_CODE = "IDENTIFICATION_ALREADY_EXISTS";

  public IdentificationAlreadyExistsException(Identification identification) {
    super(ERROR_CODE, identification.number());
  }
}
