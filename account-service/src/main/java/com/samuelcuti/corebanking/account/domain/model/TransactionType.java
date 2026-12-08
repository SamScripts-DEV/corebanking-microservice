package com.samuelcuti.corebanking.account.domain.model;

import java.math.BigDecimal;

public enum TransactionType {
  DEPOSIT,
  WITHDRAWAL,
  REVERSAL;

  private static final String ZERO_OR_MISSING_AMOUNT_MESSAGE =
      "Transaction amount is required and must be different from zero";

  public static TransactionType fromSignedAmount(BigDecimal amount) {
    if (amount == null || amount.signum() == 0) {
      throw new IllegalArgumentException(ZERO_OR_MISSING_AMOUNT_MESSAGE);
    }
    return amount.signum() > 0 ? DEPOSIT : WITHDRAWAL;
  }

  boolean isReversible() {
    return this != REVERSAL;
  }
}
