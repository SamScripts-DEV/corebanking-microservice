package com.samuelcuti.corebanking.account.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import com.samuelcuti.corebanking.account.domain.exception.InvalidDateRangeException;
import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ReportPeriodTest {

  private static final LocalDate FEBRUARY_FIRST = LocalDate.of(2022, 2, 1);
  private static final LocalDate FEBRUARY_TENTH = LocalDate.of(2022, 2, 10);
  private static final Instant FEBRUARY_FIRST_LOCAL_MIDNIGHT =
      Instant.parse("2022-02-01T05:00:00Z");
  private static final Instant FEBRUARY_TENTH_LOCAL_MIDNIGHT =
      Instant.parse("2022-02-10T05:00:00Z");
  private static final Instant FEBRUARY_ELEVENTH_LOCAL_MIDNIGHT =
      Instant.parse("2022-02-11T05:00:00Z");
  private static final Instant FEBRUARY_TENTH_EIGHT_PM_LOCAL =
      Instant.parse("2022-02-11T01:00:00Z");
  private static final Instant FEBRUARY_NINTH_LAST_MICROSECOND_LOCAL =
      Instant.parse("2022-02-10T04:59:59.999999Z");
  private static final String INVALID_DATE_RANGE_CODE = "INVALID_DATE_RANGE";
  private static final String MISSING_BOUND_MESSAGE = "Report period bounds";

  @Test
  void boundsAreGuayaquilMidnightsExpressedInUtc() {
    ReportPeriod period = new ReportPeriod(FEBRUARY_FIRST, FEBRUARY_TENTH);

    assertThat(period.startInclusive()).isEqualTo(FEBRUARY_FIRST_LOCAL_MIDNIGHT);
    assertThat(period.endExclusive()).isEqualTo(FEBRUARY_ELEVENTH_LOCAL_MIDNIGHT);
  }

  @Test
  void singleDayCoversTheWholeLocalDay() {
    ReportPeriod period = new ReportPeriod(FEBRUARY_TENTH, FEBRUARY_TENTH);

    assertThat(period.startInclusive()).isEqualTo(FEBRUARY_TENTH_LOCAL_MIDNIGHT);
    assertThat(period.endExclusive()).isEqualTo(FEBRUARY_ELEVENTH_LOCAL_MIDNIGHT);
  }

  @Test
  void eveningMovementBelongsToItsLocalDayAlthoughUtcIsAlreadyTheNextDay() {
    ReportPeriod period = new ReportPeriod(FEBRUARY_TENTH, FEBRUARY_TENTH);

    assertThat(FEBRUARY_TENTH_EIGHT_PM_LOCAL)
        .isAfterOrEqualTo(period.startInclusive())
        .isBefore(period.endExclusive());
  }

  @Test
  void lateMovementOfThePreviousLocalDayIsOutsideThePeriod() {
    ReportPeriod period = new ReportPeriod(FEBRUARY_TENTH, FEBRUARY_TENTH);

    assertThat(FEBRUARY_NINTH_LAST_MICROSECOND_LOCAL).isBefore(period.startInclusive());
  }

  @ParameterizedTest
  @CsvSource({
    "2022-01-01, 2022-12-31",
    "2023-03-01, 2024-02-29",
    "2024-02-29, 2025-02-28",
    "2022-02-10, 2022-02-10"
  })
  void periodOfAtMostOneYearIsAccepted(LocalDate from, LocalDate to) {
    ReportPeriod period = new ReportPeriod(from, to);

    assertThat(period.from()).isEqualTo(from);
    assertThat(period.to()).isEqualTo(to);
  }

  @ParameterizedTest
  @CsvSource({"2022-02-10, 2022-02-01", "2022-02-11, 2022-02-10"})
  void invertedPeriodIsRejected(LocalDate from, LocalDate to) {
    assertRejectedAsInvalidDateRange(from, to);
  }

  @ParameterizedTest
  @CsvSource({
    "2022-01-01, 2023-01-01",
    "2023-02-28, 2024-02-28",
    "2023-02-28, 2024-02-29",
    "2024-02-28, 2025-02-28",
    "2024-02-29, 2025-03-01"
  })
  void periodLongerThanOneYearIsRejected(LocalDate from, LocalDate to) {
    assertRejectedAsInvalidDateRange(from, to);
  }

  @ParameterizedTest
  @CsvSource({", 2022-02-10", "2022-02-01, ", ","})
  void missingBoundIsRejectedAsProgrammingError(LocalDate from, LocalDate to) {
    assertThatIllegalArgumentException()
        .isThrownBy(() -> new ReportPeriod(from, to))
        .withMessageContaining(MISSING_BOUND_MESSAGE);
  }

  private static void assertRejectedAsInvalidDateRange(LocalDate from, LocalDate to) {
    InvalidDateRangeException exception =
        catchThrowableOfType(InvalidDateRangeException.class, () -> new ReportPeriod(from, to));

    assertThat(exception.errorCode()).isEqualTo(INVALID_DATE_RANGE_CODE);
    assertThat(exception.messageArguments()).isEmpty();
  }
}
