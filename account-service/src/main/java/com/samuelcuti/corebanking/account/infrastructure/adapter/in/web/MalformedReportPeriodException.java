package com.samuelcuti.corebanking.account.infrastructure.adapter.in.web;

import java.io.Serial;
import java.time.format.DateTimeParseException;

final class MalformedReportPeriodException extends RuntimeException {

  @Serial private static final long serialVersionUID = 1L;

  private static final String MESSAGE =
      "The report period must be two ISO-8601 dates separated by a comma";

  MalformedReportPeriodException() {
    super(MESSAGE);
  }

  MalformedReportPeriodException(DateTimeParseException cause) {
    super(MESSAGE, cause);
  }
}
