package com.samuelcuti.corebanking.account.infrastructure.adapter.in.web;

import com.samuelcuti.corebanking.account.domain.model.ReportPeriod;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.time.temporal.ChronoField;

final class ReportPeriodParameter {

  static final String NAME = "fecha";

  private static final int YEAR_DIGITS = 4;
  private static final int MONTH_DIGITS = 2;
  private static final int DAY_DIGITS = 2;
  private static final char DATE_SEPARATOR = '-';
  private static final DateTimeFormatter ISO_DATE_WITH_FOUR_DIGIT_YEAR =
      new DateTimeFormatterBuilder()
          .appendValue(ChronoField.YEAR, YEAR_DIGITS)
          .appendLiteral(DATE_SEPARATOR)
          .appendValue(ChronoField.MONTH_OF_YEAR, MONTH_DIGITS)
          .appendLiteral(DATE_SEPARATOR)
          .appendValue(ChronoField.DAY_OF_MONTH, DAY_DIGITS)
          .toFormatter()
          .withResolverStyle(ResolverStyle.STRICT);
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
      return LocalDate.parse(bound, ISO_DATE_WITH_FOUR_DIGIT_YEAR);
    } catch (DateTimeParseException exception) {
      throw new MalformedReportPeriodException(exception);
    }
  }
}
