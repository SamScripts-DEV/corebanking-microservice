package com.samuelcuti.corebanking.account.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.junit.jupiter.params.provider.EnumSource.Mode.EXCLUDE;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class TransactionTypeTest {

  private static final String MARIANELA_MONTALVO_DEPOSIT = "600";
  private static final String JUAN_OSORIO_DEPOSIT = "150.00";
  private static final String SMALLEST_DEPOSIT = "0.01";
  private static final String JOSE_LEMA_WITHDRAWAL = "-575";
  private static final String MARIANELA_MONTALVO_WITHDRAWAL = "-540.00";
  private static final String SMALLEST_WITHDRAWAL = "-0.01";
  private static final String INVALID_AMOUNT_MESSAGE = "Transaction amount";
  private static final String REVERSAL = "REVERSAL";

  @ParameterizedTest
  @ValueSource(strings = {MARIANELA_MONTALVO_DEPOSIT, JUAN_OSORIO_DEPOSIT, SMALLEST_DEPOSIT})
  void positiveAmountIsDeposit(String amount) {
    assertThat(TransactionType.fromSignedAmount(new BigDecimal(amount)))
        .isEqualTo(TransactionType.DEPOSIT);
  }

  @ParameterizedTest
  @ValueSource(strings = {JOSE_LEMA_WITHDRAWAL, MARIANELA_MONTALVO_WITHDRAWAL, SMALLEST_WITHDRAWAL})
  void negativeAmountIsWithdrawal(String amount) {
    assertThat(TransactionType.fromSignedAmount(new BigDecimal(amount)))
        .isEqualTo(TransactionType.WITHDRAWAL);
  }

  @ParameterizedTest
  @NullSource
  @ValueSource(strings = {"0", "0.00", "-0.00"})
  void zeroOrMissingAmountIsRejected(String amount) {
    BigDecimal candidate = amount == null ? null : new BigDecimal(amount);

    assertThatIllegalArgumentException()
        .isThrownBy(() -> TransactionType.fromSignedAmount(candidate))
        .withMessageContaining(INVALID_AMOUNT_MESSAGE);
  }

  @ParameterizedTest
  @EnumSource(mode = EXCLUDE, names = REVERSAL)
  void everyTypeExceptReversalIsReversible(TransactionType type) {
    assertThat(type.isReversible()).isTrue();
  }

  @Test
  void reversalIsNotReversible() {
    assertThat(TransactionType.REVERSAL.isReversible()).isFalse();
  }
}
