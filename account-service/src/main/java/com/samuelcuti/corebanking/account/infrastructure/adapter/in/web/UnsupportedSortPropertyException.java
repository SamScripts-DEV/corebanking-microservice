package com.samuelcuti.corebanking.account.infrastructure.adapter.in.web;

import java.io.Serial;

final class UnsupportedSortPropertyException extends RuntimeException {

  @Serial private static final long serialVersionUID = 1L;

  private static final String MESSAGE_FORMAT = "Unsupported sort property: %s";

  private final String supportedProperties;

  UnsupportedSortPropertyException(String property, String supportedProperties) {
    super(MESSAGE_FORMAT.formatted(property));
    this.supportedProperties = supportedProperties;
  }

  String supportedProperties() {
    return supportedProperties;
  }
}
