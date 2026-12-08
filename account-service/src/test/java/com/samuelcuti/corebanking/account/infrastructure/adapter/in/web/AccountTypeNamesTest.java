package com.samuelcuti.corebanking.account.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.catchThrowable;

import com.samuelcuti.corebanking.account.domain.model.AccountType;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.context.support.ResourceBundleMessageSource;

class AccountTypeNamesTest {

  private static final Pattern ACCEPTED_NAMES = Pattern.compile(AccountTypeNames.ACCEPTED_NAMES);
  private static final List<String> DOCUMENT_NAMES =
      List.of("SAVINGS", "Ahorro", "Ahorros", "CHECKING", "Corriente");
  private static final String PLAZO_FIJO = "Plazo fijo";
  private static final String EMPTY = "";
  private static final String PLURAL_SUFFIX = "s";
  private static final String SPACE = " ";
  private static final int LAST_CHARACTER_LENGTH = 1;
  private static final String MESSAGES_BASENAME = "messages";
  private static final String TYPE_PATTERN_MESSAGE_CODE = "Pattern.type";
  private static final String NON_LETTERS = "\\P{L}+";

  @ParameterizedTest
  @CsvSource({
    "SAVINGS, SAVINGS",
    "Ahorro, SAVINGS",
    "Ahorros, SAVINGS",
    "CHECKING, CHECKING",
    "Corriente, CHECKING"
  })
  void documentNameIsTranslatedToDomainType(String name, AccountType expected) {
    AccountType type = AccountTypeNames.toAccountType(name);

    assertThat(type).isEqualTo(expected);
  }

  @ParameterizedTest
  @MethodSource("documentNamesAndTheirNearMisses")
  void patternAcceptsExactlyTheNamesThatTranslate(String candidate) {
    boolean acceptedByPattern = ACCEPTED_NAMES.matcher(candidate).matches();

    Throwable translationFailure = catchThrowable(() -> AccountTypeNames.toAccountType(candidate));

    assertThat(translationFailure == null).as(candidate).isEqualTo(acceptedByPattern);
  }

  @Test
  void unknownNameFailsNamingTheReceivedValue() {
    assertThatIllegalArgumentException()
        .isThrownBy(() -> AccountTypeNames.toAccountType(PLAZO_FIJO))
        .withMessageContaining(PLAZO_FIJO);
  }

  @Test
  void typeValidationMessageListsExactlyTheAcceptedNames() {
    ResourceBundleMessageSource messages = new ResourceBundleMessageSource();
    messages.setBasename(MESSAGES_BASENAME);
    messages.setDefaultEncoding(StandardCharsets.UTF_8.name());

    String typeMessage = messages.getMessage(TYPE_PATTERN_MESSAGE_CODE, null, Locale.ROOT);

    assertThat(typeMessage.split(NON_LETTERS))
        .filteredOn(word -> ACCEPTED_NAMES.matcher(word).matches())
        .containsExactlyInAnyOrderElementsOf(DOCUMENT_NAMES);
  }

  private static Stream<String> documentNamesAndTheirNearMisses() {
    return Stream.concat(
            DOCUMENT_NAMES.stream().flatMap(AccountTypeNamesTest::withNearMisses),
            Stream.of(PLAZO_FIJO, EMPTY))
        .distinct();
  }

  private static Stream<String> withNearMisses(String name) {
    return Stream.of(
        name,
        name.toLowerCase(Locale.ROOT),
        name.toUpperCase(Locale.ROOT),
        name + PLURAL_SUFFIX,
        name.substring(0, name.length() - LAST_CHARACTER_LENGTH),
        SPACE + name,
        name + SPACE);
  }
}
