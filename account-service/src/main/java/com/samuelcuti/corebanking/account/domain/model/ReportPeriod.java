package com.samuelcuti.corebanking.account.domain.model;

import com.samuelcuti.corebanking.account.domain.exception.InvalidDateRangeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

public record ReportPeriod(LocalDate from, LocalDate to) {

  private static final ZoneId STATEMENT_ZONE = ZoneId.of("America/Guayaquil");
  private static final long MAXIMUM_LENGTH_IN_YEARS = 1L;
  private static final String MISSING_BOUND_MESSAGE = "Report period bounds are required";

  public ReportPeriod {
    if (from == null || to == null) {
      throw new IllegalArgumentException(MISSING_BOUND_MESSAGE);
    }
    if (from.isAfter(to) || exceedsMaximumLength(from, to)) {
      throw new InvalidDateRangeException();
    }
  }

  public Instant startInclusive() {
    return startOf(from);
  }

  public Instant endExclusive() {
    return startOf(to.plusDays(1));
  }

  private static boolean exceedsMaximumLength(LocalDate from, LocalDate to) {
    return !from.isAfter(to.minusYears(MAXIMUM_LENGTH_IN_YEARS));
  }

  private static Instant startOf(LocalDate day) {
    return day.atStartOfDay(STATEMENT_ZONE).toInstant();
  }
}
