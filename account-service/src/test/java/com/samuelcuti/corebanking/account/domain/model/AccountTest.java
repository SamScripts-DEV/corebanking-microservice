package com.samuelcuti.corebanking.account.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import com.samuelcuti.corebanking.account.domain.exception.AccountHasBalanceException;
import com.samuelcuti.corebanking.account.domain.exception.AccountInactiveException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class AccountTest {

  private static final UUID JOSE_LEMA_ID = UUID.fromString("9a3e5c1b-7d2f-4b8a-a6e4-2c1f0d9b7e35");
  private static final UUID MARIANELA_MONTALVO_ID =
      UUID.fromString("5c2d8e4f-1a3b-4c6d-9e8f-7a1b2c3d4e5f");
  private static final UUID JUAN_OSORIO_ID =
      UUID.fromString("8f1c3a7e-2b9d-4e6f-a1c5-7d3b9e2f4a68");
  private static final String JOSE_LEMA_SAVINGS_NUMBER = "478758";
  private static final String MARIANELA_MONTALVO_CHECKING_NUMBER = "225487";
  private static final String JUAN_OSORIO_SAVINGS_NUMBER = "495878";
  private static final String TEN_DIGITS = "4787580001";
  private static final String FIVE_DIGITS = "47875";
  private static final String ELEVEN_DIGITS = "47875800001";
  private static final String WITH_LETTER = "47875A";
  private static final String ARABIC_INDIC_DIGITS = "٤٧٨٧٥٨";
  private static final BigDecimal JOSE_LEMA_INITIAL_BALANCE = new BigDecimal("2000");
  private static final BigDecimal JOSE_LEMA_INITIAL_BALANCE_WITH_CENTS = new BigDecimal("2000.00");
  private static final BigDecimal MARIANELA_MONTALVO_INITIAL_BALANCE = new BigDecimal("100");
  private static final BigDecimal JOSE_LEMA_BALANCE_AFTER_WITHDRAWAL = new BigDecimal("1425.5");
  private static final BigDecimal JUAN_OSORIO_DEPOSIT = new BigDecimal("150");
  private static final String NEGATIVE = "-575.00";
  private static final BigDecimal NEGATIVE_AMOUNT = new BigDecimal(NEGATIVE);
  private static final String THREE_DECIMALS = "10.005";
  private static final String FOURTEEN_INTEGER_DIGITS = "10000000000000.00";
  private static final String THIRTEEN_INTEGER_DIGITS = "9999999999999.99";
  private static final int MONEY_SCALE = 2;
  private static final String INVALID_ACCOUNT_NUMBER_MESSAGE = "Account number";
  private static final String INVALID_INITIAL_BALANCE_MESSAGE = "Initial balance";
  private static final String MISSING_TYPE_MESSAGE = "Account type";
  private static final String MISSING_CUSTOMER_ID_MESSAGE = "Customer id";
  private static final String ACCOUNT_HAS_BALANCE_CODE = "ACCOUNT_HAS_BALANCE";
  private static final String ACCOUNT_INACTIVE_CODE = "ACCOUNT_INACTIVE";
  private static final String TAMPERED_ARGUMENT = "000000";
  private static final Instant MOVEMENT_TIME = Instant.parse("2026-02-10T14:30:00Z");
  private static final BigDecimal JOSE_LEMA_BALANCE_AFTER_575_WITHDRAWAL = new BigDecimal("1425");

  @Test
  void openCreatesActiveAccountWithAvailableBalanceEqualToInitialBalance() {
    Account account = joseLemaSavings();

    assertThat(account.accountNumber()).isEqualTo(JOSE_LEMA_SAVINGS_NUMBER);
    assertThat(account.type()).isEqualTo(AccountType.SAVINGS);
    assertThat(account.customerId()).isEqualTo(JOSE_LEMA_ID);
    assertThat(account.active()).isTrue();
    assertThat(account.initialBalance())
        .isEqualByComparingTo(JOSE_LEMA_INITIAL_BALANCE)
        .hasScaleOf(MONEY_SCALE);
    assertThat(account.availableBalance())
        .isEqualByComparingTo(account.initialBalance())
        .hasScaleOf(MONEY_SCALE);
  }

  @Test
  void openAcceptsZeroInitialBalance() {
    Account account = juanOsorioSavings();

    assertThat(account.accountNumber()).isEqualTo(JUAN_OSORIO_SAVINGS_NUMBER);
    assertThat(account.active()).isTrue();
    assertThat(account.initialBalance()).isZero().hasScaleOf(MONEY_SCALE);
    assertThat(account.availableBalance()).isZero().hasScaleOf(MONEY_SCALE);
  }

  @ParameterizedTest
  @ValueSource(strings = {"100", "100.0", "100.000"})
  void openNormalizesInitialBalanceToTwoDecimals(BigDecimal initialBalance) {
    Account account =
        Account.open(
            MARIANELA_MONTALVO_CHECKING_NUMBER,
            AccountType.CHECKING,
            initialBalance,
            MARIANELA_MONTALVO_ID);

    assertThat(account.initialBalance())
        .isEqualByComparingTo(MARIANELA_MONTALVO_INITIAL_BALANCE)
        .hasScaleOf(MONEY_SCALE);
    assertThat(account.availableBalance())
        .isEqualByComparingTo(MARIANELA_MONTALVO_INITIAL_BALANCE)
        .hasScaleOf(MONEY_SCALE);
  }

  @ParameterizedTest
  @ValueSource(strings = {JOSE_LEMA_SAVINGS_NUMBER, TEN_DIGITS})
  void openAcceptsAccountNumberAtLengthBoundaries(String accountNumber) {
    Account account =
        Account.open(accountNumber, AccountType.SAVINGS, JOSE_LEMA_INITIAL_BALANCE, JOSE_LEMA_ID);

    assertThat(account.accountNumber()).isEqualTo(accountNumber);
  }

  @ParameterizedTest
  @NullAndEmptySource
  @ValueSource(strings = {FIVE_DIGITS, ELEVEN_DIGITS, WITH_LETTER, ARABIC_INDIC_DIGITS})
  void openRejectsAccountNumberThatIsNotSixToTenAsciiDigits(String accountNumber) {
    assertThatIllegalArgumentException()
        .isThrownBy(() ->
            Account.open(
                accountNumber, AccountType.SAVINGS, JOSE_LEMA_INITIAL_BALANCE, JOSE_LEMA_ID))
        .withMessageContaining(INVALID_ACCOUNT_NUMBER_MESSAGE);
  }

  @Test
  void openAcceptsInitialBalanceWithThirteenIntegerDigits() {
    BigDecimal largestStorableBalance = new BigDecimal(THIRTEEN_INTEGER_DIGITS);

    Account account =
        Account.open(
            JOSE_LEMA_SAVINGS_NUMBER, AccountType.SAVINGS, largestStorableBalance, JOSE_LEMA_ID);

    assertThat(account.initialBalance())
        .isEqualByComparingTo(largestStorableBalance)
        .hasScaleOf(MONEY_SCALE);
  }

  @ParameterizedTest
  @NullSource
  @ValueSource(strings = {NEGATIVE, THREE_DECIMALS, FOURTEEN_INTEGER_DIGITS})
  void openRejectsInitialBalanceThatCannotBeStored(BigDecimal initialBalance) {
    assertThatIllegalArgumentException()
        .isThrownBy(() ->
            Account.open(
                JOSE_LEMA_SAVINGS_NUMBER, AccountType.SAVINGS, initialBalance, JOSE_LEMA_ID))
        .withMessageContaining(INVALID_INITIAL_BALANCE_MESSAGE);
  }

  @Test
  void openRejectsMissingType() {
    assertThatIllegalArgumentException()
        .isThrownBy(() ->
            Account.open(JOSE_LEMA_SAVINGS_NUMBER, null, JOSE_LEMA_INITIAL_BALANCE, JOSE_LEMA_ID))
        .withMessageContaining(MISSING_TYPE_MESSAGE);
  }

  @Test
  void openRejectsMissingCustomerId() {
    assertThatIllegalArgumentException()
        .isThrownBy(() ->
            Account.open(
                JOSE_LEMA_SAVINGS_NUMBER, AccountType.SAVINGS, JOSE_LEMA_INITIAL_BALANCE, null))
        .withMessageContaining(MISSING_CUSTOMER_ID_MESSAGE);
  }

  @Test
  void deactivateMarksAccountWithZeroBalanceInactive() {
    Account account = juanOsorioSavings();

    account.deactivate();

    assertThat(account.active()).isFalse();
  }

  @Test
  void deactivateFailsWhenAccountHasBalance() {
    Account account = joseLemaSavings();

    AccountHasBalanceException exception =
        catchThrowableOfType(AccountHasBalanceException.class, account::deactivate);

    assertThat(exception.errorCode()).isEqualTo(ACCOUNT_HAS_BALANCE_CODE);
    assertThat(exception.messageArguments()).containsExactly(JOSE_LEMA_SAVINGS_NUMBER);
    assertThat(account.active()).isTrue();
    assertThat(account.availableBalance()).isEqualByComparingTo(JOSE_LEMA_INITIAL_BALANCE);
  }

  @Test
  void deactivateFailsWhenAccountIsAlreadyInactive() {
    Account account = inactiveJuanOsorioSavings();

    AccountInactiveException exception =
        catchThrowableOfType(AccountInactiveException.class, account::deactivate);

    assertThat(exception.errorCode()).isEqualTo(ACCOUNT_INACTIVE_CODE);
    assertThat(exception.messageArguments()).containsExactly(JUAN_OSORIO_SAVINGS_NUMBER);
    assertThat(account.active()).isFalse();
  }

  @Test
  void changeTypeReplacesTypeOfActiveAccount() {
    Account account = joseLemaSavings();

    account.changeType(AccountType.CHECKING);

    assertThat(account.type()).isEqualTo(AccountType.CHECKING);
  }

  @Test
  void changeTypeFailsWhenAccountIsInactive() {
    Account account = inactiveJuanOsorioSavings();

    AccountInactiveException exception =
        catchThrowableOfType(
            AccountInactiveException.class, () -> account.changeType(AccountType.CHECKING));

    assertThat(exception.errorCode()).isEqualTo(ACCOUNT_INACTIVE_CODE);
    assertThat(exception.messageArguments()).containsExactly(JUAN_OSORIO_SAVINGS_NUMBER);
    assertThat(account.type()).isEqualTo(AccountType.SAVINGS);
  }

  @Test
  void changeTypeRejectsMissingTypeAndKeepsCurrentOne() {
    Account account = joseLemaSavings();

    assertThatIllegalArgumentException()
        .isThrownBy(() -> account.changeType(null))
        .withMessageContaining(MISSING_TYPE_MESSAGE);
    assertThat(account.type()).isEqualTo(AccountType.SAVINGS);
  }

  @Test
  void changeInitialBalanceAlsoResetsAvailableBalance() {
    Account account = joseLemaSavings();

    account.changeInitialBalance(JOSE_LEMA_BALANCE_AFTER_WITHDRAWAL);

    assertThat(account.initialBalance())
        .isEqualByComparingTo(JOSE_LEMA_BALANCE_AFTER_WITHDRAWAL)
        .hasScaleOf(MONEY_SCALE);
    assertThat(account.availableBalance())
        .isEqualByComparingTo(JOSE_LEMA_BALANCE_AFTER_WITHDRAWAL)
        .hasScaleOf(MONEY_SCALE);
  }

  @Test
  void changeInitialBalanceToSameAmountKeepsAvailableBalance() {
    Account account = joseLemaSavings();
    account.apply(NEGATIVE_AMOUNT, MOVEMENT_TIME);

    account.changeInitialBalance(JOSE_LEMA_INITIAL_BALANCE);

    assertThat(account.initialBalance()).isEqualByComparingTo(JOSE_LEMA_INITIAL_BALANCE);
    assertThat(account.availableBalance())
        .isEqualByComparingTo(JOSE_LEMA_BALANCE_AFTER_575_WITHDRAWAL);
  }

  @Test
  void changeInitialBalanceRejectsNegativeAmountAndKeepsBothBalances() {
    Account account = joseLemaSavings();

    assertThatIllegalArgumentException()
        .isThrownBy(() -> account.changeInitialBalance(NEGATIVE_AMOUNT))
        .withMessageContaining(INVALID_INITIAL_BALANCE_MESSAGE);
    assertThat(account.initialBalance()).isEqualByComparingTo(JOSE_LEMA_INITIAL_BALANCE);
    assertThat(account.availableBalance()).isEqualByComparingTo(JOSE_LEMA_INITIAL_BALANCE);
  }

  @Test
  void changeInitialBalanceFailsWhenAccountIsInactive() {
    Account account = inactiveJuanOsorioSavings();

    AccountInactiveException exception =
        catchThrowableOfType(
            AccountInactiveException.class,
            () -> account.changeInitialBalance(JUAN_OSORIO_DEPOSIT));

    assertThat(exception.errorCode()).isEqualTo(ACCOUNT_INACTIVE_CODE);
    assertThat(account.initialBalance()).isZero();
    assertThat(account.availableBalance()).isZero();
  }

  @Test
  void exceptionReturnsDefensiveCopyOfMessageArguments() {
    Account account = joseLemaSavings();
    AccountHasBalanceException exception =
        catchThrowableOfType(AccountHasBalanceException.class, account::deactivate);
    String[] exposedArguments = exception.messageArguments();

    exposedArguments[0] = TAMPERED_ARGUMENT;

    assertThat(exception.messageArguments()).containsExactly(JOSE_LEMA_SAVINGS_NUMBER);
  }

  @Test
  void accountIsEqualToItself() {
    Account account = joseLemaSavings();

    boolean equalToItself = account.equals(account);

    assertThat(equalToItself).isTrue();
  }

  @Test
  void transientAccountsWithSameDataAreNotEqual() {
    Account first = joseLemaSavings();
    Account second = joseLemaSavings();

    assertThat(first).isNotEqualTo(second);
  }

  @Test
  void accountIsNotEqualToObjectOfAnotherType() {
    Account account = joseLemaSavings();

    assertThat(account).isNotEqualTo(account.accountNumber());
  }

  @Test
  void hashCodeIsTheSameRegardlessOfState() {
    Account activeJoseLema = joseLemaSavings();
    Account inactiveJuanOsorio = inactiveJuanOsorioSavings();

    assertThat(activeJoseLema).hasSameHashCodeAs(inactiveJuanOsorio);
  }

  private static Account joseLemaSavings() {
    return Account.open(
        JOSE_LEMA_SAVINGS_NUMBER, AccountType.SAVINGS, JOSE_LEMA_INITIAL_BALANCE, JOSE_LEMA_ID);
  }

  private static Account juanOsorioSavings() {
    return Account.open(
        JUAN_OSORIO_SAVINGS_NUMBER, AccountType.SAVINGS, BigDecimal.ZERO, JUAN_OSORIO_ID);
  }

  @Test
  void sameInitialBalanceInAnotherScaleDoesNotDiffer() {
    Account account = joseLemaSavings();

    boolean differs = account.differsFromInitialBalance(JOSE_LEMA_INITIAL_BALANCE_WITH_CENTS);

    assertThat(differs).isFalse();
  }

  @Test
  void anotherInitialBalanceDiffers() {
    Account account = joseLemaSavings();

    boolean differs = account.differsFromInitialBalance(MARIANELA_MONTALVO_INITIAL_BALANCE);

    assertThat(differs).isTrue();
  }

  @Test
  void differsFromInitialBalanceFailsWhenAccountIsInactive() {
    Account account = inactiveJuanOsorioSavings();

    AccountInactiveException exception =
        catchThrowableOfType(
            AccountInactiveException.class,
            () -> account.differsFromInitialBalance(JUAN_OSORIO_DEPOSIT));

    assertThat(exception.errorCode()).isEqualTo(ACCOUNT_INACTIVE_CODE);
    assertThat(exception.messageArguments()).containsExactly(JUAN_OSORIO_SAVINGS_NUMBER);
  }

  @ParameterizedTest
  @ValueSource(strings = {NEGATIVE, THREE_DECIMALS})
  void differsFromInitialBalanceRejectsCandidateThatCannotBeStored(BigDecimal candidate) {
    Account account = joseLemaSavings();

    assertThatIllegalArgumentException()
        .isThrownBy(() -> account.differsFromInitialBalance(candidate))
        .withMessageContaining(INVALID_INITIAL_BALANCE_MESSAGE);
  }

  private static Account inactiveJuanOsorioSavings() {
    Account account = juanOsorioSavings();
    account.deactivate();
    return account;
  }
}
