package com.samuelcuti.corebanking.account.application.port.out;

import com.samuelcuti.corebanking.account.domain.model.AccountType;
import java.math.BigDecimal;
import java.util.List;

public record StatementAccount(
    String accountNumber,
    AccountType type,
    BigDecimal initialBalance,
    BigDecimal availableBalance,
    boolean active,
    List<StatementTransaction> transactions) {

  public StatementAccount {
    transactions = List.copyOf(transactions);
  }
}
