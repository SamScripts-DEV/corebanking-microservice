package com.samuelcuti.corebanking.account.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import com.samuelcuti.corebanking.account.domain.exception.AccountInactiveException;
import com.samuelcuti.corebanking.account.domain.exception.InsufficientFundsException;
import com.samuelcuti.corebanking.account.domain.exception.TransactionAlreadyReversedException;
import com.samuelcuti.corebanking.account.domain.exception.TransactionNotReversibleException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class TransactionTest {

  private static final UUID JOSE_LEMA_ID = UUID.fromString("9a3e5c1b-7d2f-4b8a-a6e4-2c1f0d9b7e35");
  private static final UUID MARIANELA_MONTALVO_ID =
      UUID.fromString("5c2d8e4f-1a3b-4c6d-9e8f-7a1b2c3d4e5f");
  private static final UUID JUAN_OSORIO_ID =
      UUID.fromString("8f1c3a7e-2b9d-4e6f-a1c5-7d3b9e2f4a68");
  private static final String JOSE_LEMA_SAVINGS_NUMBER = "478758";
  private static final String MARIANELA_MONTALVO_SAVINGS_NUMBER = "496825";
  private static final String MARIANELA_MONTALVO_CHECKING_NUMBER = "225487";
  private static final String JUAN_OSORIO_SAVINGS_NUMBER = "495878";
  private static final BigDecimal JOSE_LEMA_INITIAL_BALANCE = new BigDecimal("2000");
  private static final BigDecimal JOSE_LEMA_WITHDRAWAL = new BigDecimal("-575");
  private static final BigDecimal JOSE_LEMA_WITHDRAWAL_REFUND = new BigDecimal("575");
  private static final BigDecimal JOSE_LEMA_BALANCE_AFTER_WITHDRAWAL = new BigDecimal("1425");
  private static final BigDecimal MARIANELA_SAVINGS_INITIAL_BALANCE = new BigDecimal("540");
  private static final BigDecimal MARIANELA_SAVINGS_WITHDRAWAL = new BigDecimal("-540");
  private static final BigDecimal MARIANELA_CHECKING_INITIAL_BALANCE = new BigDecimal("100");
  private static final BigDecimal MARIANELA_CHECKING_DEPOSIT = new BigDecimal("600");
  private static final BigDecimal MARIANELA_CHECKING_DEPOSIT_REFUND = new BigDecimal("-600");
  private static final BigDecimal MARIANELA_CHECKING_WITHDRAWAL = new BigDecimal("-650");
  private static final BigDecimal MARIANELA_CHECKING_BALANCE_AFTER_WITHDRAWAL =
      new BigDecimal("50");
  private static final BigDecimal JUAN_OSORIO_DEPOSIT = new BigDecimal("150");
  private static final BigDecimal JUAN_OSORIO_FULL_WITHDRAWAL = new BigDecimal("-150");
  private static final BigDecimal JUAN_OSORIO_UNCOVERED_WITHDRAWAL = new BigDecimal("-200");
  private static final String ZERO = "0";
  private static final String THREE_DECIMALS = "0.001";
  private static final String FOURTEEN_INTEGER_DIGITS = "10000000000000";
  private static final Instant MOVEMENT_TIME = Instant.parse("2026-02-10T14:30:00Z");
  private static final Instant LATER_MOVEMENT_TIME = Instant.parse("2026-02-10T14:45:00Z");
  private static final Instant REVERSAL_TIME = Instant.parse("2026-02-10T15:00:00Z");
  private static final Instant LATER_REVERSAL_TIME = Instant.parse("2026-02-10T15:15:00Z");
  private static final int MONEY_SCALE = 2;
  private static final String INVALID_AMOUNT_MESSAGE = "Transaction amount";
  private static final String MISSING_TIME_MESSAGE = "Transaction time";
  private static final String INSUFFICIENT_FUNDS_CODE = "INSUFFICIENT_FUNDS";
  private static final String ACCOUNT_INACTIVE_CODE = "ACCOUNT_INACTIVE";
  private static final String TRANSACTION_ALREADY_REVERSED_CODE = "TRANSACTION_ALREADY_REVERSED";
  private static final String TRANSACTION_NOT_REVERSIBLE_CODE = "TRANSACTION_NOT_REVERSIBLE";

  @Nested
  class Apply {

    @Test
    void withdrawalFromJoseLemaSavingsLeavesBalanceOf1425() {
      Account account = joseLemaSavings();

      Transaction withdrawal = account.apply(JOSE_LEMA_WITHDRAWAL, MOVEMENT_TIME);

      assertThat(withdrawal.transactionId()).isNotNull();
      assertThat(withdrawal.accountNumber()).isEqualTo(JOSE_LEMA_SAVINGS_NUMBER);
      assertThat(withdrawal.type()).isEqualTo(TransactionType.WITHDRAWAL);
      assertThat(withdrawal.amount())
          .isEqualByComparingTo(JOSE_LEMA_WITHDRAWAL)
          .hasScaleOf(MONEY_SCALE);
      assertThat(withdrawal.balanceAfter())
          .isEqualByComparingTo(JOSE_LEMA_BALANCE_AFTER_WITHDRAWAL)
          .hasScaleOf(MONEY_SCALE);
      assertThat(withdrawal.occurredAt()).isEqualTo(MOVEMENT_TIME);
      assertThat(withdrawal.status()).isEqualTo(TransactionStatus.POSTED);
      assertThat(withdrawal.reversalOf()).isNull();
      assertThat(account.availableBalance())
          .isEqualByComparingTo(JOSE_LEMA_BALANCE_AFTER_WITHDRAWAL)
          .hasScaleOf(MONEY_SCALE);
    }

    @Test
    void depositIntoJuanOsorioSavingsRaisesBalanceTo150() {
      Account account = juanOsorioSavings();

      Transaction deposit = account.apply(JUAN_OSORIO_DEPOSIT, MOVEMENT_TIME);

      assertThat(deposit.type()).isEqualTo(TransactionType.DEPOSIT);
      assertThat(deposit.amount())
          .isEqualByComparingTo(JUAN_OSORIO_DEPOSIT)
          .hasScaleOf(MONEY_SCALE);
      assertThat(deposit.balanceAfter())
          .isEqualByComparingTo(JUAN_OSORIO_DEPOSIT)
          .hasScaleOf(MONEY_SCALE);
      assertThat(account.availableBalance()).isEqualByComparingTo(JUAN_OSORIO_DEPOSIT);
    }

    @Test
    void withdrawalOfWholeBalanceLeavesMarianelaMontalvoSavingsAtZero() {
      Account account = marianelaMontalvoSavings();

      Transaction withdrawal = account.apply(MARIANELA_SAVINGS_WITHDRAWAL, MOVEMENT_TIME);

      assertThat(withdrawal.balanceAfter()).isZero().hasScaleOf(MONEY_SCALE);
      assertThat(account.availableBalance()).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {"150", "150.0", "150.000"})
    void amountIsNormalizedToTwoDecimals(BigDecimal amount) {
      Account account = juanOsorioSavings();

      Transaction deposit = account.apply(amount, MOVEMENT_TIME);

      assertThat(deposit.amount())
          .isEqualByComparingTo(JUAN_OSORIO_DEPOSIT)
          .hasScaleOf(MONEY_SCALE);
    }

    @Test
    void withdrawalShouldFailWhenBalanceIsInsufficient() {
      Account account = juanOsorioSavings();

      InsufficientFundsException exception =
          catchThrowableOfType(
              InsufficientFundsException.class,
              () -> account.apply(JUAN_OSORIO_UNCOVERED_WITHDRAWAL, MOVEMENT_TIME));

      assertThat(exception.errorCode()).isEqualTo(INSUFFICIENT_FUNDS_CODE);
      assertThat(exception.messageArguments()).isEmpty();
      assertThat(account.availableBalance()).isZero();
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {ZERO, THREE_DECIMALS, FOURTEEN_INTEGER_DIGITS})
    void amountThatIsMissingZeroOrNotStorableIsRejected(BigDecimal amount) {
      Account account = joseLemaSavings();

      assertThatIllegalArgumentException()
          .isThrownBy(() -> account.apply(amount, MOVEMENT_TIME))
          .withMessageContaining(INVALID_AMOUNT_MESSAGE);
      assertThat(account.availableBalance()).isEqualByComparingTo(JOSE_LEMA_INITIAL_BALANCE);
    }

    @Test
    void movementWithoutTimeIsRejectedAndBalanceIsKept() {
      Account account = joseLemaSavings();

      assertThatIllegalArgumentException()
          .isThrownBy(() -> account.apply(JOSE_LEMA_WITHDRAWAL, null))
          .withMessageContaining(MISSING_TIME_MESSAGE);
      assertThat(account.availableBalance()).isEqualByComparingTo(JOSE_LEMA_INITIAL_BALANCE);
    }

    @Test
    void movementOnInactiveAccountIsRejected() {
      Account account = juanOsorioSavings();
      account.deactivate();

      AccountInactiveException exception =
          catchThrowableOfType(
              AccountInactiveException.class,
              () -> account.apply(JUAN_OSORIO_DEPOSIT, MOVEMENT_TIME));

      assertThat(exception.errorCode()).isEqualTo(ACCOUNT_INACTIVE_CODE);
      assertThat(exception.messageArguments()).containsExactly(JUAN_OSORIO_SAVINGS_NUMBER);
      assertThat(account.availableBalance()).isZero();
    }

    @Test
    void eachMovementGetsItsOwnTransactionId() {
      Account account = joseLemaSavings();
      Transaction first = account.apply(JOSE_LEMA_WITHDRAWAL, MOVEMENT_TIME);

      Transaction second = account.apply(JOSE_LEMA_WITHDRAWAL, LATER_MOVEMENT_TIME);

      assertThat(second.transactionId()).isNotNull().isNotEqualTo(first.transactionId());
    }
  }

  @Nested
  class Reverse {

    @Test
    void reversingJoseLemaWithdrawalRestoresBalanceTo2000() {
      Account account = joseLemaSavings();
      Transaction withdrawal = account.apply(JOSE_LEMA_WITHDRAWAL, MOVEMENT_TIME);

      Transaction reversal = account.reverse(withdrawal, REVERSAL_TIME);

      assertThat(reversal.transactionId()).isNotNull().isNotEqualTo(withdrawal.transactionId());
      assertThat(reversal.accountNumber()).isEqualTo(JOSE_LEMA_SAVINGS_NUMBER);
      assertThat(reversal.type()).isEqualTo(TransactionType.REVERSAL);
      assertThat(reversal.amount())
          .isEqualByComparingTo(JOSE_LEMA_WITHDRAWAL_REFUND)
          .hasScaleOf(MONEY_SCALE);
      assertThat(reversal.balanceAfter())
          .isEqualByComparingTo(JOSE_LEMA_INITIAL_BALANCE)
          .hasScaleOf(MONEY_SCALE);
      assertThat(reversal.occurredAt()).isEqualTo(REVERSAL_TIME);
      assertThat(reversal.status()).isEqualTo(TransactionStatus.POSTED);
      assertThat(reversal.reversalOf()).isSameAs(withdrawal);
      assertThat(withdrawal.status()).isEqualTo(TransactionStatus.REVERSED);
      assertThat(account.availableBalance())
          .isEqualByComparingTo(JOSE_LEMA_INITIAL_BALANCE)
          .hasScaleOf(MONEY_SCALE);
    }

    @Test
    void reversingMarianelaMontalvoDepositRestoresBalanceTo100() {
      Account account = marianelaMontalvoChecking();
      Transaction deposit = account.apply(MARIANELA_CHECKING_DEPOSIT, MOVEMENT_TIME);

      Transaction reversal = account.reverse(deposit, REVERSAL_TIME);

      assertThat(reversal.amount())
          .isEqualByComparingTo(MARIANELA_CHECKING_DEPOSIT_REFUND)
          .hasScaleOf(MONEY_SCALE);
      assertThat(reversal.balanceAfter())
          .isEqualByComparingTo(MARIANELA_CHECKING_INITIAL_BALANCE)
          .hasScaleOf(MONEY_SCALE);
      assertThat(deposit.status()).isEqualTo(TransactionStatus.REVERSED);
      assertThat(account.availableBalance())
          .isEqualByComparingTo(MARIANELA_CHECKING_INITIAL_BALANCE);
    }

    @Test
    void reversalShouldFailWhenItWouldLeaveBalanceNegative() {
      Account account = marianelaMontalvoChecking();
      Transaction deposit = account.apply(MARIANELA_CHECKING_DEPOSIT, MOVEMENT_TIME);
      account.apply(MARIANELA_CHECKING_WITHDRAWAL, LATER_MOVEMENT_TIME);

      InsufficientFundsException exception =
          catchThrowableOfType(
              InsufficientFundsException.class, () -> account.reverse(deposit, REVERSAL_TIME));

      assertThat(exception.errorCode()).isEqualTo(INSUFFICIENT_FUNDS_CODE);
      assertThat(deposit.status()).isEqualTo(TransactionStatus.POSTED);
      assertThat(account.availableBalance())
          .isEqualByComparingTo(MARIANELA_CHECKING_BALANCE_AFTER_WITHDRAWAL)
          .hasScaleOf(MONEY_SCALE);
    }

    @Test
    void reversingTwiceShouldFailWithAlreadyReversed() {
      Account account = joseLemaSavings();
      Transaction withdrawal = account.apply(JOSE_LEMA_WITHDRAWAL, MOVEMENT_TIME);
      account.reverse(withdrawal, REVERSAL_TIME);

      TransactionAlreadyReversedException exception =
          catchThrowableOfType(
              TransactionAlreadyReversedException.class,
              () -> account.reverse(withdrawal, LATER_REVERSAL_TIME));

      assertThat(exception.errorCode()).isEqualTo(TRANSACTION_ALREADY_REVERSED_CODE);
      assertThat(exception.messageArguments())
          .containsExactly(withdrawal.transactionId().toString());
      assertThat(withdrawal.status()).isEqualTo(TransactionStatus.REVERSED);
      assertThat(account.availableBalance()).isEqualByComparingTo(JOSE_LEMA_INITIAL_BALANCE);
    }

    @Test
    void reversingAReversalShouldFailAsNotReversible() {
      Account account = joseLemaSavings();
      Transaction withdrawal = account.apply(JOSE_LEMA_WITHDRAWAL, MOVEMENT_TIME);
      Transaction reversal = account.reverse(withdrawal, REVERSAL_TIME);

      TransactionNotReversibleException exception =
          catchThrowableOfType(
              TransactionNotReversibleException.class,
              () -> account.reverse(reversal, LATER_REVERSAL_TIME));

      assertThat(exception.errorCode()).isEqualTo(TRANSACTION_NOT_REVERSIBLE_CODE);
      assertThat(exception.messageArguments()).containsExactly(reversal.transactionId().toString());
      assertThat(reversal.status()).isEqualTo(TransactionStatus.POSTED);
      assertThat(account.availableBalance()).isEqualByComparingTo(JOSE_LEMA_INITIAL_BALANCE);
    }

    @Test
    void reversingMovementOfAnotherAccountIsRejected() {
      Account joseLema = joseLemaSavings();
      Account marianelaMontalvo = marianelaMontalvoChecking();
      Transaction withdrawal = joseLema.apply(JOSE_LEMA_WITHDRAWAL, MOVEMENT_TIME);

      assertThatIllegalArgumentException()
          .isThrownBy(() -> marianelaMontalvo.reverse(withdrawal, REVERSAL_TIME))
          .withMessageContaining(MARIANELA_MONTALVO_CHECKING_NUMBER)
          .withMessageContaining(withdrawal.transactionId().toString());
      assertThat(withdrawal.status()).isEqualTo(TransactionStatus.POSTED);
      assertThat(joseLema.availableBalance())
          .isEqualByComparingTo(JOSE_LEMA_BALANCE_AFTER_WITHDRAWAL);
      assertThat(marianelaMontalvo.availableBalance())
          .isEqualByComparingTo(MARIANELA_CHECKING_INITIAL_BALANCE);
    }

    @Test
    void reversingOnInactiveAccountIsRejected() {
      Account account = juanOsorioSavings();
      account.apply(JUAN_OSORIO_DEPOSIT, MOVEMENT_TIME);
      Transaction withdrawal = account.apply(JUAN_OSORIO_FULL_WITHDRAWAL, LATER_MOVEMENT_TIME);
      account.deactivate();

      AccountInactiveException exception =
          catchThrowableOfType(
              AccountInactiveException.class, () -> account.reverse(withdrawal, REVERSAL_TIME));

      assertThat(exception.errorCode()).isEqualTo(ACCOUNT_INACTIVE_CODE);
      assertThat(exception.messageArguments()).containsExactly(JUAN_OSORIO_SAVINGS_NUMBER);
      assertThat(withdrawal.status()).isEqualTo(TransactionStatus.POSTED);
      assertThat(account.availableBalance()).isZero();
    }

    @Test
    void reversingWithoutTimeIsRejectedAndOriginalStaysPosted() {
      Account account = joseLemaSavings();
      Transaction withdrawal = account.apply(JOSE_LEMA_WITHDRAWAL, MOVEMENT_TIME);

      assertThatIllegalArgumentException()
          .isThrownBy(() -> account.reverse(withdrawal, null))
          .withMessageContaining(MISSING_TIME_MESSAGE);
      assertThat(withdrawal.status()).isEqualTo(TransactionStatus.POSTED);
      assertThat(account.availableBalance())
          .isEqualByComparingTo(JOSE_LEMA_BALANCE_AFTER_WITHDRAWAL);
    }
  }

  @Nested
  class Identity {

    @Test
    void transactionIsEqualToItself() {
      Transaction withdrawal = joseLemaSavings().apply(JOSE_LEMA_WITHDRAWAL, MOVEMENT_TIME);

      boolean equalToItself = withdrawal.equals(withdrawal);

      assertThat(equalToItself).isTrue();
    }

    @Test
    void transientTransactionsAreNotEqual() {
      Account account = joseLemaSavings();
      Transaction first = account.apply(JOSE_LEMA_WITHDRAWAL, MOVEMENT_TIME);
      Transaction second = account.apply(JOSE_LEMA_WITHDRAWAL, LATER_MOVEMENT_TIME);

      assertThat(first).isNotEqualTo(second);
    }

    @Test
    void transactionIsNotEqualToObjectOfAnotherType() {
      Transaction withdrawal = joseLemaSavings().apply(JOSE_LEMA_WITHDRAWAL, MOVEMENT_TIME);

      assertThat(withdrawal).isNotEqualTo(withdrawal.transactionId());
    }

    @Test
    void hashCodeIsTheSameRegardlessOfState() {
      Account joseLema = joseLemaSavings();
      Transaction reversedWithdrawal = joseLema.apply(JOSE_LEMA_WITHDRAWAL, MOVEMENT_TIME);
      joseLema.reverse(reversedWithdrawal, REVERSAL_TIME);
      Transaction juanOsorioDeposit = juanOsorioSavings().apply(JUAN_OSORIO_DEPOSIT, MOVEMENT_TIME);

      assertThat(reversedWithdrawal).hasSameHashCodeAs(juanOsorioDeposit);
    }
  }

  private static Account joseLemaSavings() {
    return Account.open(
        JOSE_LEMA_SAVINGS_NUMBER, AccountType.SAVINGS, JOSE_LEMA_INITIAL_BALANCE, JOSE_LEMA_ID);
  }

  private static Account marianelaMontalvoSavings() {
    return Account.open(
        MARIANELA_MONTALVO_SAVINGS_NUMBER,
        AccountType.SAVINGS,
        MARIANELA_SAVINGS_INITIAL_BALANCE,
        MARIANELA_MONTALVO_ID);
  }

  private static Account marianelaMontalvoChecking() {
    return Account.open(
        MARIANELA_MONTALVO_CHECKING_NUMBER,
        AccountType.CHECKING,
        MARIANELA_CHECKING_INITIAL_BALANCE,
        MARIANELA_MONTALVO_ID);
  }

  private static Account juanOsorioSavings() {
    return Account.open(
        JUAN_OSORIO_SAVINGS_NUMBER, AccountType.SAVINGS, BigDecimal.ZERO, JUAN_OSORIO_ID);
  }
}
