package com.samuelcuti.corebanking.customer.infrastructure.adapter.in.web;

import java.io.Serial;

final class UnsupportedSortPropertyException extends RuntimeException {

  @Serial private static final long serialVersionUID = 1L;

  private static final String MESSAGE_FORMAT = "Unsupported sort property: %s";

  private final String property;

  UnsupportedSortPropertyException(String property) {
    super(MESSAGE_FORMAT.formatted(property));
    this.property = property;
  }

  String property() {
    return property;
  }
}
