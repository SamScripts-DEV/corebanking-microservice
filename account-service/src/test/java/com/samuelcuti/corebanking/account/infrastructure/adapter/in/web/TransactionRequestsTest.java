package com.samuelcuti.corebanking.account.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.lang.annotation.Annotation;
import java.math.BigDecimal;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class TransactionRequestsTest {

  private static final ValidatorFactory VALIDATOR_FACTORY =
      Validation.buildDefaultValidatorFactory();
  private static final Validator VALIDATOR = VALIDATOR_FACTORY.getValidator();

  private static final String ACCOUNT_NUMBER = "accountNumber";
  private static final String AMOUNT = "amount";
  private static final int REQUEST_KINDS = 2;

  private static final String JOSE_LEMA_SAVINGS_NUMBER = "478758";
  private static final String FIVE_DIGITS = "47875";
  private static final String WITH_LETTER = "47875A";

  private static final String JOSE_LEMA_WITHDRAWAL = "-575";
  private static final String MARIANELA_MONTALVO_DEPOSIT = "600";
  private static final String ONE_CENT = "0.01";
  private static final String MINUS_ONE_CENT = "-0.01";
  private static final String LARGEST_STORABLE_WITHDRAWAL = "-9999999999999.99";
  private static final String ZERO = "0";
  private static final String ZERO_WITH_CENTS = "0.00";
  private static final String NEGATIVE_ZERO_WITH_CENTS = "-0.00";
  private static final String THREE_DECIMALS = "-575.123";
  private static final String FOURTEEN_INTEGER_DIGITS = "10000000000000.00";

  @AfterAll
  static void closeValidatorFactory() {
    VALIDATOR_FACTORY.close();
  }

  @Test
  void joseLemaWithdrawalHasNoViolations() {
    TransactionRequest joseLema =
        new TransactionRequest(JOSE_LEMA_SAVINGS_NUMBER, new BigDecimal(JOSE_LEMA_WITHDRAWAL));

    List<Violation> violations = violationsOf(joseLema);

    assertThat(violations).isEmpty();
  }

  @Test
  void requestsWithoutValuesBreakOnlyNotNull() {
    Stream<Object> empty =
        Stream.of(new TransactionRequest(null, null), new TransactionCorrectionRequest(null));

    List<Violation> violations = violationsOfEach(empty);

    assertThat(violations)
        .containsExactlyInAnyOrder(
            new Violation(ACCOUNT_NUMBER, NotNull.class),
            new Violation(AMOUNT, NotNull.class),
            new Violation(AMOUNT, NotNull.class));
  }

  @ParameterizedTest
  @ValueSource(strings = {FIVE_DIGITS, WITH_LETTER})
  void registrationWithAccountNumberOutsideSixToTenDigitsBreaksPattern(String accountNumber) {
    TransactionRequest registration =
        new TransactionRequest(accountNumber, new BigDecimal(JOSE_LEMA_WITHDRAWAL));

    List<Violation> violations = violationsOf(registration);

    assertThat(violations).containsExactly(new Violation(ACCOUNT_NUMBER, Pattern.class));
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        JOSE_LEMA_WITHDRAWAL,
        MARIANELA_MONTALVO_DEPOSIT,
        ONE_CENT,
        MINUS_ONE_CENT,
        LARGEST_STORABLE_WITHDRAWAL
      })
  void signedAmountWithinStorableRangeIsAcceptedByEveryRequest(BigDecimal amount) {
    List<Violation> violations = violationsOfEach(requestsWithAmount(amount));

    assertThat(violations).isEmpty();
  }

  @ParameterizedTest
  @ValueSource(strings = {ZERO, ZERO_WITH_CENTS, NEGATIVE_ZERO_WITH_CENTS})
  void zeroAmountBreaksNonZeroOnEveryRequest(BigDecimal amount) {
    List<Violation> violations = violationsOfEach(requestsWithAmount(amount));

    assertThat(violations)
        .hasSize(REQUEST_KINDS)
        .containsOnly(new Violation(AMOUNT, NonZero.class));
  }

  @ParameterizedTest
  @ValueSource(strings = {THREE_DECIMALS, FOURTEEN_INTEGER_DIGITS})
  void amountBeyondMoneyPrecisionBreaksDigitsOnEveryRequest(BigDecimal amount) {
    List<Violation> violations = violationsOfEach(requestsWithAmount(amount));

    assertThat(violations).hasSize(REQUEST_KINDS).containsOnly(new Violation(AMOUNT, Digits.class));
  }

  private static Stream<Object> requestsWithAmount(BigDecimal amount) {
    return Stream.of(
        new TransactionRequest(JOSE_LEMA_SAVINGS_NUMBER, amount),
        new TransactionCorrectionRequest(amount));
  }

  private static List<Violation> violationsOfEach(Stream<Object> requests) {
    return requests.flatMap(request -> violationsOf(request).stream()).toList();
  }

  private static List<Violation> violationsOf(Object request) {
    return VALIDATOR.validate(request).stream().map(TransactionRequestsTest::toViolation).toList();
  }

  private static Violation toViolation(ConstraintViolation<Object> violation) {
    return new Violation(
        violation.getPropertyPath().toString(),
        violation.getConstraintDescriptor().getAnnotation().annotationType());
  }

  private record Violation(String property, Class<? extends Annotation> constraint) {}
}
