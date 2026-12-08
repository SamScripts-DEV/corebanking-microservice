package com.samuelcuti.corebanking.account.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.arguments;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.lang.annotation.Annotation;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

class AccountRequestsTest {

  private static final ValidatorFactory VALIDATOR_FACTORY =
      Validation.buildDefaultValidatorFactory();
  private static final Validator VALIDATOR = VALIDATOR_FACTORY.getValidator();

  private static final String ACCOUNT_NUMBER = "accountNumber";
  private static final String TYPE = "type";
  private static final String INITIAL_BALANCE = "initialBalance";
  private static final String CUSTOMER_ID = "customerId";
  private static final int REQUEST_KINDS = 3;

  private static final UUID JOSE_LEMA_ID = UUID.fromString("9a3e5c1b-7d2f-4b8a-a6e4-2c1f0d9b7e35");
  private static final String JOSE_LEMA_SAVINGS_NUMBER = "478758";
  private static final String TEN_DIGITS = "4787580001";
  private static final String FIVE_DIGITS = "47875";
  private static final String ELEVEN_DIGITS = "47875800001";
  private static final String WITH_LETTER = "47875A";
  private static final String ARABIC_INDIC_DIGITS = "٤٧٨٧٥٨";
  private static final String EMPTY = "";

  private static final String SAVINGS = "SAVINGS";
  private static final String AHORRO = "Ahorro";
  private static final String AHORROS = "Ahorros";
  private static final String CHECKING = "CHECKING";
  private static final String CORRIENTE = "Corriente";
  private static final String PLAZO_FIJO = "Plazo fijo";
  private static final String LOWERCASE_AHORRO = "ahorro";
  private static final String UPPERCASE_AHORRO = "AHORRO";
  private static final String TITLE_CASE_SAVINGS = "Savings";

  private static final BigDecimal JOSE_LEMA_INITIAL_BALANCE = new BigDecimal("2000");
  private static final String ZERO = "0";
  private static final String ZERO_WITH_CENTS = "0.00";
  private static final String THIRTEEN_INTEGER_DIGITS = "9999999999999.99";
  private static final BigDecimal NEGATIVE = new BigDecimal("-575.00");
  private static final BigDecimal ONE_CENT_BELOW_ZERO = new BigDecimal("-0.01");
  private static final BigDecimal THREE_DECIMALS = new BigDecimal("100.000");
  private static final BigDecimal FOURTEEN_INTEGER_DIGITS = new BigDecimal("10000000000000.00");

  @AfterAll
  static void closeValidatorFactory() {
    VALIDATOR_FACTORY.close();
  }

  @Nested
  class RequiredFields {

    @Test
    void joseLemaOpeningHasNoViolations() {
      AccountRequest joseLema =
          new AccountRequest(
              JOSE_LEMA_SAVINGS_NUMBER, AHORRO, JOSE_LEMA_INITIAL_BALANCE, JOSE_LEMA_ID);

      List<Violation> violations = violationsOf(joseLema);

      assertThat(violations).isEmpty();
    }

    @Test
    void openingWithoutValuesBreaksNotNullOnEveryField() {
      AccountRequest empty = new AccountRequest(null, null, null, null);

      List<Violation> violations = violationsOf(empty);

      assertThat(violations)
          .containsExactlyInAnyOrder(
              new Violation(ACCOUNT_NUMBER, NotNull.class),
              new Violation(TYPE, NotNull.class),
              new Violation(INITIAL_BALANCE, NotNull.class),
              new Violation(CUSTOMER_ID, NotNull.class));
    }

    @Test
    void replacementWithoutValuesBreaksNotNullOnBothFields() {
      AccountReplaceRequest empty = new AccountReplaceRequest(null, null);

      List<Violation> violations = violationsOf(empty);

      assertThat(violations)
          .containsExactlyInAnyOrder(
              new Violation(TYPE, NotNull.class), new Violation(INITIAL_BALANCE, NotNull.class));
    }

    @Test
    void patchWithoutValuesHasNoViolations() {
      AccountPatchRequest empty = new AccountPatchRequest(null, null);

      List<Violation> violations = violationsOf(empty);

      assertThat(violations).isEmpty();
    }
  }

  @Nested
  class AccountNumber {

    @ParameterizedTest
    @ValueSource(strings = {JOSE_LEMA_SAVINGS_NUMBER, TEN_DIGITS})
    void numberOnLengthBoundaryIsAccepted(String accountNumber) {
      AccountRequest opening =
          new AccountRequest(accountNumber, AHORRO, JOSE_LEMA_INITIAL_BALANCE, JOSE_LEMA_ID);

      List<Violation> violations = violationsOf(opening);

      assertThat(violations).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {FIVE_DIGITS, ELEVEN_DIGITS, WITH_LETTER, ARABIC_INDIC_DIGITS, EMPTY})
    void numberThatIsNotSixToTenAsciiDigitsBreaksPattern(String accountNumber) {
      AccountRequest opening =
          new AccountRequest(accountNumber, AHORRO, JOSE_LEMA_INITIAL_BALANCE, JOSE_LEMA_ID);

      List<Violation> violations = violationsOf(opening);

      assertThat(violations).containsExactly(new Violation(ACCOUNT_NUMBER, Pattern.class));
    }
  }

  @Nested
  class TypeName {

    @ParameterizedTest
    @ValueSource(strings = {SAVINGS, AHORRO, AHORROS, CHECKING, CORRIENTE})
    void documentNameIsAcceptedByEveryRequest(String type) {
      List<Violation> violations = violationsOfEach(requestsWithType(type));

      assertThat(violations).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(
        strings = {PLAZO_FIJO, LOWERCASE_AHORRO, UPPERCASE_AHORRO, TITLE_CASE_SAVINGS, EMPTY})
    void unsupportedNameBreaksPatternOnEveryRequest(String type) {
      List<Violation> violations = violationsOfEach(requestsWithType(type));

      assertThat(violations)
          .hasSize(REQUEST_KINDS)
          .containsOnly(new Violation(TYPE, Pattern.class));
    }
  }

  @Nested
  class InitialBalance {

    @ParameterizedTest
    @ValueSource(strings = {ZERO, ZERO_WITH_CENTS, THIRTEEN_INTEGER_DIGITS})
    void balanceWithinStorableRangeIsAcceptedByEveryRequest(BigDecimal initialBalance) {
      List<Violation> violations = violationsOfEach(requestsWithInitialBalance(initialBalance));

      assertThat(violations).isEmpty();
    }

    @ParameterizedTest
    @MethodSource("balancesBreakingMoneyRules")
    void balanceBreakingMoneyRuleIsReportedByEveryRequest(
        BigDecimal initialBalance, Class<? extends Annotation> constraint) {
      List<Violation> violations = violationsOfEach(requestsWithInitialBalance(initialBalance));

      assertThat(violations)
          .hasSize(REQUEST_KINDS)
          .containsOnly(new Violation(INITIAL_BALANCE, constraint));
    }

    private static Stream<Arguments> balancesBreakingMoneyRules() {
      return Stream.of(
          arguments(NEGATIVE, DecimalMin.class),
          arguments(ONE_CENT_BELOW_ZERO, DecimalMin.class),
          arguments(THREE_DECIMALS, Digits.class),
          arguments(FOURTEEN_INTEGER_DIGITS, Digits.class));
    }
  }

  private static Stream<Object> requestsWithType(String type) {
    return Stream.of(
        new AccountRequest(JOSE_LEMA_SAVINGS_NUMBER, type, JOSE_LEMA_INITIAL_BALANCE, JOSE_LEMA_ID),
        new AccountReplaceRequest(type, JOSE_LEMA_INITIAL_BALANCE),
        new AccountPatchRequest(type, null));
  }

  private static Stream<Object> requestsWithInitialBalance(BigDecimal initialBalance) {
    return Stream.of(
        new AccountRequest(JOSE_LEMA_SAVINGS_NUMBER, AHORRO, initialBalance, JOSE_LEMA_ID),
        new AccountReplaceRequest(AHORRO, initialBalance),
        new AccountPatchRequest(null, initialBalance));
  }

  private static List<Violation> violationsOfEach(Stream<Object> requests) {
    return requests.flatMap(request -> violationsOf(request).stream()).toList();
  }

  private static List<Violation> violationsOf(Object request) {
    return VALIDATOR.validate(request).stream().map(AccountRequestsTest::toViolation).toList();
  }

  private static Violation toViolation(ConstraintViolation<Object> violation) {
    return new Violation(
        violation.getPropertyPath().toString(),
        violation.getConstraintDescriptor().getAnnotation().annotationType());
  }

  private record Violation(String property, Class<? extends Annotation> constraint) {}
}
