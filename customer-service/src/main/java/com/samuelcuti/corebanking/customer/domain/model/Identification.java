package com.samuelcuti.corebanking.customer.domain.model;

import com.samuelcuti.corebanking.customer.domain.exception.InvalidIdentificationException;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.util.regex.Pattern;
import java.util.stream.IntStream;

@Embeddable
public record Identification(
    @Column(name = "identification", nullable = false, length = Identification.LENGTH)
        String number) {

  private static final int LENGTH = 10;
  private static final Pattern ONLY_DIGITS = Pattern.compile("\\d{" + LENGTH + "}");
  private static final int PROVINCE_CODE_LENGTH = 2;
  private static final int FIRST_PROVINCE = 1;
  private static final int LAST_PROVINCE = 24;
  private static final int FOREIGN_RESIDENTS_PROVINCE = 30;
  private static final int THIRD_DIGIT_INDEX = 2;
  private static final int MAX_THIRD_DIGIT = 5;
  private static final int[] COEFFICIENTS = {2, 1, 2, 1, 2, 1, 2, 1, 2};
  private static final int CHECK_DIGIT_INDEX = COEFFICIENTS.length;
  private static final int MAX_SINGLE_DIGIT = 9;
  private static final int MODULUS = 10;

  public Identification {
    if (!isValid(number)) {
      throw new InvalidIdentificationException(number);
    }
  }

  private static boolean isValid(String candidate) {
    return candidate != null
        && ONLY_DIGITS.matcher(candidate).matches()
        && hasValidProvince(candidate)
        && hasValidThirdDigit(candidate)
        && hasValidCheckDigit(candidate);
  }

  private static boolean hasValidProvince(String candidate) {
    int province = Integer.parseInt(candidate.substring(0, PROVINCE_CODE_LENGTH));
    return (province >= FIRST_PROVINCE && province <= LAST_PROVINCE)
        || province == FOREIGN_RESIDENTS_PROVINCE;
  }

  private static boolean hasValidThirdDigit(String candidate) {
    return digitAt(candidate, THIRD_DIGIT_INDEX) <= MAX_THIRD_DIGIT;
  }

  private static boolean hasValidCheckDigit(String candidate) {
    int weightedSum =
        IntStream.range(0, COEFFICIENTS.length)
            .map(index -> reduceToSingleDigit(digitAt(candidate, index) * COEFFICIENTS[index]))
            .sum();
    int expectedCheckDigit = (MODULUS - weightedSum % MODULUS) % MODULUS;
    return digitAt(candidate, CHECK_DIGIT_INDEX) == expectedCheckDigit;
  }

  private static int reduceToSingleDigit(int product) {
    return product > MAX_SINGLE_DIGIT ? product - MAX_SINGLE_DIGIT : product;
  }

  private static int digitAt(String candidate, int index) {
    return candidate.charAt(index) - '0';
  }
}
