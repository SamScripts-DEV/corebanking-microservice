package com.samuelcuti.corebanking.customer.domain.exception;

import java.io.Serial;

public abstract class DomainException extends RuntimeException {

  @Serial private static final long serialVersionUID = 1L;

  private final String errorCode;
  private final String[] messageArguments;

  protected DomainException(String errorCode, String... messageArguments) {
    super(errorCode);
    this.errorCode = errorCode;
    this.messageArguments = messageArguments.clone();
  }

  public String errorCode() {
    return errorCode;
  }

  public String[] messageArguments() {
    return messageArguments.clone();
  }
}
