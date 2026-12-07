package com.samuelcuti.corebanking.customer.infrastructure.adapter.in.web;

import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.JOSE_LEMA_NAME;
import static com.samuelcuti.corebanking.customer.infrastructure.adapter.in.web.CustomerRequestTestBuilder.JOSE_LEMA_PASSWORD;
import static com.samuelcuti.corebanking.customer.infrastructure.adapter.in.web.CustomerRequestTestBuilder.aJoseLemaRequest;
import static com.samuelcuti.corebanking.customer.infrastructure.adapter.in.web.CustomerRequestTestBuilder.anEmptyRequest;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.arguments;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.lang.annotation.Annotation;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class CustomerRequestsTest {

  private static final ValidatorFactory VALIDATOR_FACTORY =
      Validation.buildDefaultValidatorFactory();
  private static final Validator VALIDATOR = VALIDATOR_FACTORY.getValidator();

  private static final String NAME = "name";
  private static final String GENDER = "gender";
  private static final String AGE = "age";
  private static final String IDENTIFICATION = "identification";
  private static final String ADDRESS = "address";
  private static final String PHONE = "phone";
  private static final String PASSWORD = "password";

  private static final int UNDERAGE = 17;
  private static final String WRONG_CHECK_DIGIT_IDENTIFICATION = "1712345670";
  private static final String NINE_DIGIT_IDENTIFICATION = "100245678";
  private static final String ELEVEN_DIGIT_IDENTIFICATION = "10024567860";
  private static final String IDENTIFICATION_WITH_LETTER = "100245678A";
  private static final String PHONE_WITHOUT_LEADING_ZERO = "198254785";
  private static final String EIGHT_DIGIT_PHONE = "09825478";
  private static final String ELEVEN_DIGIT_PHONE = "09825478512";
  private static final String TEN_DIGIT_MOBILE_PHONE = "0998254785";
  private static final String EMPTY = "";
  private static final String ONLY_SPACES = "   ";
  private static final String MULTILINE_ADDRESS = "Otavalo sn\ny principal";

  private static final String ASCII_CHARACTER = "a";
  private static final String NAME_AT_MAX_LENGTH =
      ASCII_CHARACTER.repeat(CustomerRequest.NAME_MAX_LENGTH);
  private static final String NAME_OVER_MAX_LENGTH =
      ASCII_CHARACTER.repeat(CustomerRequest.NAME_MAX_LENGTH + 1);
  private static final String ADDRESS_AT_MAX_LENGTH =
      ASCII_CHARACTER.repeat(CustomerRequest.ADDRESS_MAX_LENGTH);
  private static final String ADDRESS_OVER_MAX_LENGTH =
      ASCII_CHARACTER.repeat(CustomerRequest.ADDRESS_MAX_LENGTH + 1);
  private static final String PASSWORD_UNDER_MIN_LENGTH =
      ASCII_CHARACTER.repeat(CustomerRequest.PASSWORD_MIN_LENGTH - 1);

  private static final String N_WITH_TILDE = "\u00f1";
  private static final int UTF8_BYTES_OF_N_WITH_TILDE = 2;
  private static final String PASSWORD_OF_72_ASCII_BYTES =
      ASCII_CHARACTER.repeat(CustomerRequest.PASSWORD_MAX_BYTES);
  private static final String PASSWORD_OF_73_ASCII_BYTES =
      ASCII_CHARACTER.repeat(CustomerRequest.PASSWORD_MAX_BYTES + 1);
  private static final String PASSWORD_OF_36_N_WITH_TILDE_IN_72_BYTES =
      N_WITH_TILDE.repeat(CustomerRequest.PASSWORD_MAX_BYTES / UTF8_BYTES_OF_N_WITH_TILDE);
  private static final String PASSWORD_OF_37_N_WITH_TILDE_IN_74_BYTES =
      N_WITH_TILDE.repeat(CustomerRequest.PASSWORD_MAX_BYTES / UTF8_BYTES_OF_N_WITH_TILDE + 1);
  private static final String PASSWORD_OF_72_CHARACTERS_IN_73_BYTES =
      ASCII_CHARACTER.repeat(CustomerRequest.PASSWORD_MAX_BYTES - 1) + N_WITH_TILDE;

  private static final String MASKED_PASSWORD = "password=****";
  private static final String ABSENT_PASSWORD = "password=null";
  private static final String VISIBLE_NAME = "name=" + JOSE_LEMA_NAME;

  @AfterAll
  static void closeValidatorFactory() {
    VALIDATOR_FACTORY.close();
  }

  @Nested
  class FullRequest {

    @Test
    void joseLemaRequestHasNoViolations() {
      CustomerRequest joseLema = aJoseLemaRequest().build();

      List<Violation> violations = violationsOf(joseLema);

      assertThat(violations).isEmpty();
    }

    @Test
    void missingFieldsBreakPresenceConstraints() {
      CustomerRequest empty = anEmptyRequest().build();

      List<Violation> violations = violationsOf(empty);

      assertThat(violations)
          .containsExactlyInAnyOrder(
              new Violation(NAME, NotBlank.class),
              new Violation(GENDER, NotNull.class),
              new Violation(AGE, NotNull.class),
              new Violation(IDENTIFICATION, NotNull.class),
              new Violation(ADDRESS, NotBlank.class),
              new Violation(PHONE, NotNull.class),
              new Violation(PASSWORD, NotNull.class));
    }

    @Test
    void underageIsAcceptedBecauseAgeRangeIsDomainInvariant() {
      CustomerRequest underageJoseLema = aJoseLemaRequest().withAge(UNDERAGE).build();

      List<Violation> violations = violationsOf(underageJoseLema);

      assertThat(violations).isEmpty();
    }

    @Test
    void identificationWithWrongCheckDigitIsAcceptedBecauseAlgorithmLivesInDomain() {
      CustomerRequest withWrongCheckDigit =
          aJoseLemaRequest().withIdentification(WRONG_CHECK_DIGIT_IDENTIFICATION).build();

      List<Violation> violations = violationsOf(withWrongCheckDigit);

      assertThat(violations).isEmpty();
    }

    @ParameterizedTest
    @MethodSource("requestsOnFormatBoundaries")
    void valueOnFormatBoundaryIsAccepted(CustomerRequest request) {
      List<Violation> violations = violationsOf(request);

      assertThat(violations).isEmpty();
    }

    @ParameterizedTest
    @MethodSource("requestsBreakingFormatRules")
    void valueBreakingFormatRuleIsReportedOnItsProperty(
        CustomerRequest request, String property, Class<? extends Annotation> constraint) {
      List<Violation> violations = violationsOf(request);

      assertThat(violations).containsExactly(new Violation(property, constraint));
    }

    private static Stream<CustomerRequest> requestsOnFormatBoundaries() {
      return Stream.of(
          aJoseLemaRequest().withName(NAME_AT_MAX_LENGTH).build(),
          aJoseLemaRequest().withAddress(ADDRESS_AT_MAX_LENGTH).build(),
          aJoseLemaRequest().withPhone(TEN_DIGIT_MOBILE_PHONE).build());
    }

    private static Stream<Arguments> requestsBreakingFormatRules() {
      return Stream.of(
          arguments(aJoseLemaRequest().withName(ONLY_SPACES).build(), NAME, NotBlank.class),
          arguments(aJoseLemaRequest().withName(NAME_OVER_MAX_LENGTH).build(), NAME, Size.class),
          arguments(aJoseLemaRequest().withAddress(EMPTY).build(), ADDRESS, NotBlank.class),
          arguments(
              aJoseLemaRequest().withAddress(ADDRESS_OVER_MAX_LENGTH).build(), ADDRESS, Size.class),
          arguments(
              aJoseLemaRequest().withIdentification(NINE_DIGIT_IDENTIFICATION).build(),
              IDENTIFICATION,
              Pattern.class),
          arguments(
              aJoseLemaRequest().withIdentification(ELEVEN_DIGIT_IDENTIFICATION).build(),
              IDENTIFICATION,
              Pattern.class),
          arguments(
              aJoseLemaRequest().withIdentification(IDENTIFICATION_WITH_LETTER).build(),
              IDENTIFICATION,
              Pattern.class),
          arguments(
              aJoseLemaRequest().withPhone(PHONE_WITHOUT_LEADING_ZERO).build(),
              PHONE,
              Pattern.class),
          arguments(aJoseLemaRequest().withPhone(EIGHT_DIGIT_PHONE).build(), PHONE, Pattern.class),
          arguments(aJoseLemaRequest().withPhone(ELEVEN_DIGIT_PHONE).build(), PHONE, Pattern.class),
          arguments(
              aJoseLemaRequest().withPassword(PASSWORD_UNDER_MIN_LENGTH).build(),
              PASSWORD,
              Size.class));
    }
  }

  @Nested
  class PatchRequest {

    @ParameterizedTest
    @MethodSource("patchesWithoutViolations")
    void absentOrWellFormedFieldsHaveNoViolations(CustomerPatchRequest patch) {
      List<Violation> violations = violationsOf(patch);

      assertThat(violations).isEmpty();
    }

    @ParameterizedTest
    @MethodSource("patchesBreakingFormatRules")
    void presentValueBreakingFormatRuleIsReportedOnItsProperty(
        CustomerPatchRequest patch, String property, Class<? extends Annotation> constraint) {
      List<Violation> violations = violationsOf(patch);

      assertThat(violations).containsExactly(new Violation(property, constraint));
    }

    private static Stream<CustomerPatchRequest> patchesWithoutViolations() {
      return Stream.of(
          anEmptyRequest().buildPatch(),
          aJoseLemaRequest().buildPatch(),
          anEmptyRequest().withAddress(MULTILINE_ADDRESS).buildPatch());
    }

    private static Stream<Arguments> patchesBreakingFormatRules() {
      return Stream.of(
          arguments(anEmptyRequest().withName(EMPTY).buildPatch(), NAME, Pattern.class),
          arguments(anEmptyRequest().withName(ONLY_SPACES).buildPatch(), NAME, Pattern.class),
          arguments(anEmptyRequest().withAddress(EMPTY).buildPatch(), ADDRESS, Pattern.class),
          arguments(anEmptyRequest().withAddress(ONLY_SPACES).buildPatch(), ADDRESS, Pattern.class),
          arguments(anEmptyRequest().withName(NAME_OVER_MAX_LENGTH).buildPatch(), NAME, Size.class),
          arguments(
              anEmptyRequest().withAddress(ADDRESS_OVER_MAX_LENGTH).buildPatch(),
              ADDRESS,
              Size.class),
          arguments(
              anEmptyRequest().withIdentification(NINE_DIGIT_IDENTIFICATION).buildPatch(),
              IDENTIFICATION,
              Pattern.class),
          arguments(
              anEmptyRequest().withPhone(PHONE_WITHOUT_LEADING_ZERO).buildPatch(),
              PHONE,
              Pattern.class),
          arguments(
              anEmptyRequest().withPassword(PASSWORD_UNDER_MIN_LENGTH).buildPatch(),
              PASSWORD,
              Size.class));
    }
  }

  @Nested
  class PasswordByteLimit {

    @ParameterizedTest
    @MethodSource("requestsWithPasswordWithinBcryptLimit")
    void passwordUpToMaxUtf8BytesIsAccepted(Object request) {
      List<Violation> violations = violationsOf(request);

      assertThat(violations).isEmpty();
    }

    @ParameterizedTest
    @MethodSource("requestsWithPasswordOverBcryptLimit")
    void passwordOverMaxUtf8BytesBreaksMaxUtf8Bytes(Object request) {
      List<Violation> violations = violationsOf(request);

      assertThat(violations).containsExactly(new Violation(PASSWORD, MaxUtf8Bytes.class));
    }

    private static Stream<Object> requestsWithPasswordWithinBcryptLimit() {
      return Stream.of(PASSWORD_OF_72_ASCII_BYTES, PASSWORD_OF_36_N_WITH_TILDE_IN_72_BYTES)
          .flatMap(CustomerRequestsTest::fullAndPatchRequestsWith);
    }

    private static Stream<Object> requestsWithPasswordOverBcryptLimit() {
      return Stream.of(
              PASSWORD_OF_73_ASCII_BYTES,
              PASSWORD_OF_37_N_WITH_TILDE_IN_74_BYTES,
              PASSWORD_OF_72_CHARACTERS_IN_73_BYTES)
          .flatMap(CustomerRequestsTest::fullAndPatchRequestsWith);
    }
  }

  @Nested
  class PasswordMasking {

    @ParameterizedTest
    @MethodSource("requestsCarryingJoseLemaPassword")
    void toStringMasksPasswordAndKeepsProfileVisible(Object request) {
      String rendered = request.toString();

      assertThat(rendered)
          .contains(MASKED_PASSWORD, VISIBLE_NAME)
          .doesNotContain(JOSE_LEMA_PASSWORD);
    }

    @ParameterizedTest
    @MethodSource("requestsWithoutPassword")
    void toStringShowsAbsentPasswordAsNull(Object request) {
      String rendered = request.toString();

      assertThat(rendered).contains(ABSENT_PASSWORD).doesNotContain(MASKED_PASSWORD);
    }

    private static Stream<Object> requestsCarryingJoseLemaPassword() {
      return Stream.of(aJoseLemaRequest().build(), aJoseLemaRequest().buildPatch());
    }

    private static Stream<Object> requestsWithoutPassword() {
      return Stream.of(
          aJoseLemaRequest().withPassword(null).build(),
          aJoseLemaRequest().withPassword(null).buildPatch());
    }
  }

  private static Stream<Object> fullAndPatchRequestsWith(String password) {
    return Stream.of(
        aJoseLemaRequest().withPassword(password).build(),
        anEmptyRequest().withPassword(password).buildPatch());
  }

  private static List<Violation> violationsOf(Object request) {
    return VALIDATOR.validate(request).stream().map(CustomerRequestsTest::toViolation).toList();
  }

  private static Violation toViolation(ConstraintViolation<Object> violation) {
    return new Violation(
        violation.getPropertyPath().toString(),
        violation.getConstraintDescriptor().getAnnotation().annotationType());
  }

  private record Violation(String property, Class<? extends Annotation> constraint) {}
}
