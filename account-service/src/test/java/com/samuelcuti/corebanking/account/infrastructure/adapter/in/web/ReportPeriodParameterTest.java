package com.samuelcuti.corebanking.account.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import com.samuelcuti.corebanking.account.domain.exception.InvalidDateRangeException;
import com.samuelcuti.corebanking.account.domain.model.ReportPeriod;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ReportPeriodParameterTest {

  private static final String DOCUMENT_PERIOD = "2022-02-01,2022-02-10";
  private static final LocalDate PERIOD_FROM = LocalDate.of(2022, 2, 1);
  private static final LocalDate PERIOD_TO = LocalDate.of(2022, 2, 10);

  private static final String SINGLE_DATE = "2022-02-01";
  private static final String THREE_DATES = "2022-02-01,2022-02-05,2022-02-10";
  private static final String EMPTY_VALUE = "";
  private static final String MISSING_FROM = ",2022-02-10";
  private static final String MISSING_TO = "2022-02-01,";
  private static final String ONLY_SEPARATOR = ",";
  private static final String DAY_FIRST_FROM = "10/02/2022,2022-02-10";
  private static final String UNPADDED_FROM = "2022-2-1,2022-02-10";
  private static final String NONEXISTENT_FROM = "2022-02-30,2022-03-01";
  private static final String SPACE_BEFORE_TO = "2022-02-01, 2022-02-10";
  private static final String MINIMUM_SIGNED_YEARS = "-999999999-01-01,-999999999-01-02";
  private static final String FIVE_DIGIT_SIGNED_YEARS = "+10000-01-01,+10000-01-02";

  private static final String INVERTED_PERIOD = "2022-02-10,2022-02-01";
  private static final String PERIOD_LONGER_THAN_ONE_YEAR = "2022-02-01,2023-02-01";
  private static final String INVALID_DATE_RANGE_CODE = "INVALID_DATE_RANGE";

  @Test
  void documentPeriodBecomesReportPeriodWithBothBounds() {
    ReportPeriod period = ReportPeriodParameter.toReportPeriod(DOCUMENT_PERIOD);

    assertThat(period).isEqualTo(new ReportPeriod(PERIOD_FROM, PERIOD_TO));
  }

  @ParameterizedTest
  @ValueSource(strings = {SINGLE_DATE, THREE_DATES, EMPTY_VALUE})
  void toReportPeriodShouldFailWithoutCauseWhenValueIsNotTwoBoundsSeparatedByComma(String value) {
    MalformedReportPeriodException exception =
        catchThrowableOfType(
            MalformedReportPeriodException.class,
            () -> ReportPeriodParameter.toReportPeriod(value));

    assertThat(exception).hasNoCause();
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        MISSING_FROM,
        MISSING_TO,
        ONLY_SEPARATOR,
        DAY_FIRST_FROM,
        UNPADDED_FROM,
        NONEXISTENT_FROM,
        SPACE_BEFORE_TO,
        MINIMUM_SIGNED_YEARS,
        FIVE_DIGIT_SIGNED_YEARS
      })
  void toReportPeriodShouldFailKeepingParseCauseWhenBoundIsNotIsoDate(String value) {
    MalformedReportPeriodException exception =
        catchThrowableOfType(
            MalformedReportPeriodException.class,
            () -> ReportPeriodParameter.toReportPeriod(value));

    assertThat(exception).hasCauseInstanceOf(DateTimeParseException.class);
  }

  @ParameterizedTest
  @ValueSource(strings = {INVERTED_PERIOD, PERIOD_LONGER_THAN_ONE_YEAR})
  void wellFormedButInvalidRangeShouldFailAsInvalidDateRangeNotAsMalformed(String value) {
    InvalidDateRangeException exception =
        catchThrowableOfType(
            InvalidDateRangeException.class, () -> ReportPeriodParameter.toReportPeriod(value));

    assertThat(exception.errorCode()).isEqualTo(INVALID_DATE_RANGE_CODE);
  }
}
