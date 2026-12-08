package com.samuelcuti.corebanking.account.infrastructure.adapter.in.web;

import com.samuelcuti.corebanking.account.domain.model.ReportPeriod;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;

final class ReportPeriodParameter {

  static final String NAME = "fecha";

  private static final String BOUND_SEPARATOR = ",";
  private static final int KEEP_EMPTY_BOUNDS = -1;
  private static final int BOUND_COUNT = 2;
  private static final int FROM_POSITION = 0;
  private static final int TO_POSITION = 1;

  private ReportPeriodParameter() {}

  static ReportPeriod toReportPeriod(String value) {
    String[] bounds = value.split(BOUND_SEPARATOR, KEEP_EMPTY_BOUNDS);
    if (bounds.length != BOUND_COUNT) {
      throw new MalformedReportPeriodException();
    }
    return new ReportPeriod(toDate(bounds[FROM_POSITION]), toDate(bounds[TO_POSITION]));
  }

  private static LocalDate toDate(String bound) {
    try {
      return LocalDate.parse(bound);
    } catch (DateTimeParseException exception) {
      throw new MalformedReportPeriodException(exception);
    }
  }
}
