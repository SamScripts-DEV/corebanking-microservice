package com.samuelcuti.corebanking.customer.domain.model;

import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.JOSE_LEMA_IDENTIFICATION;
import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.JUAN_OSORIO_IDENTIFICATION;
import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.MARIANELA_MONTALVO_IDENTIFICATION;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import com.samuelcuti.corebanking.customer.domain.exception.InvalidIdentificationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class IdentificationTest {

  private static final String INVALID_IDENTIFICATION_CODE = "INVALID_IDENTIFICATION";
  private static final String FIRST_PROVINCE = "0112345673";
  private static final String LAST_PROVINCE = "2412345676";
  private static final String FOREIGN_RESIDENTS_PROVINCE = "3012345678";
  private static final String HIGHEST_VALID_THIRD_DIGIT = "1752345676";
  private static final String NINE_DIGITS = "100245678";
  private static final String ELEVEN_DIGITS = "10024567860";
  private static final String WITH_LETTER = "100245678A";
  private static final String ARABIC_INDIC_DIGITS =
      "\u0661\u0660\u0660\u0662\u0664\u0665\u0666\u0667\u0668\u0666";
  private static final String PROVINCE_ZERO = "0012345674";
  private static final String PROVINCE_AFTER_LAST = "2512345675";
  private static final String PROVINCE_AFTER_FOREIGN_RESIDENTS = "3112345677";
  private static final String THIRD_DIGIT_SIX = "1762345674";
  private static final String WRONG_CHECK_DIGIT = "1712345670";
  private static final String TAMPERED_ARGUMENT = "0000000000";

  @ParameterizedTest
  @ValueSource(
      strings = {
        JOSE_LEMA_IDENTIFICATION,
        MARIANELA_MONTALVO_IDENTIFICATION,
        JUAN_OSORIO_IDENTIFICATION,
        FOREIGN_RESIDENTS_PROVINCE,
        FIRST_PROVINCE,
        LAST_PROVINCE,
        HIGHEST_VALID_THIRD_DIGIT
      })
  void acceptsValidEcuadorianIdentification(String number) {
    Identification identification = new Identification(number);

    assertThat(identification.number()).isEqualTo(number);
  }

  @ParameterizedTest
  @NullAndEmptySource
  @ValueSource(strings = {NINE_DIGITS, ELEVEN_DIGITS, WITH_LETTER, ARABIC_INDIC_DIGITS})
  void rejectsValueThatIsNotTenAsciiDigits(String number) {
    assertRejectedAsInvalidIdentification(number);
  }

  @ParameterizedTest
  @ValueSource(strings = {PROVINCE_ZERO, PROVINCE_AFTER_LAST, PROVINCE_AFTER_FOREIGN_RESIDENTS})
  void rejectsProvinceOutsideOneToTwentyFourOrThirty(String number) {
    assertRejectedAsInvalidIdentification(number);
  }

  @Test
  void rejectsThirdDigitGreaterThanFive() {
    assertRejectedAsInvalidIdentification(THIRD_DIGIT_SIX);
  }

  @Test
  void rejectsWrongCheckDigit() {
    assertRejectedAsInvalidIdentification(WRONG_CHECK_DIGIT);
  }

  @Test
  void identificationsWithSameNumberAreEqual() {
    Identification joseLema = new Identification(JOSE_LEMA_IDENTIFICATION);
    Identification sameNumber = new Identification(JOSE_LEMA_IDENTIFICATION);
    Identification marianelaMontalvo = new Identification(MARIANELA_MONTALVO_IDENTIFICATION);

    assertThat(joseLema)
        .isEqualTo(sameNumber)
        .hasSameHashCodeAs(sameNumber)
        .isNotEqualTo(marianelaMontalvo);
  }

  @Test
  void exceptionReturnsDefensiveCopyOfMessageArguments() {
    InvalidIdentificationException exception =
        catchThrowableOfType(
            InvalidIdentificationException.class, () -> new Identification(WRONG_CHECK_DIGIT));
    String[] exposedArguments = exception.messageArguments();

    exposedArguments[0] = TAMPERED_ARGUMENT;

    assertThat(exception.messageArguments()).containsExactly(WRONG_CHECK_DIGIT);
  }

  private static void assertRejectedAsInvalidIdentification(String number) {
    InvalidIdentificationException exception =
        catchThrowableOfType(
            InvalidIdentificationException.class, () -> new Identification(number));

    assertThat(exception.errorCode()).isEqualTo(INVALID_IDENTIFICATION_CODE);
    assertThat(exception.messageArguments()).containsExactly(number);
  }
}
