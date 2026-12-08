package com.samuelcuti.corebanking.account.infrastructure.adapter.out.persistence;

import com.samuelcuti.corebanking.account.application.port.out.StatementAccount;
import com.samuelcuti.corebanking.account.application.port.out.StatementTransaction;
import com.samuelcuti.corebanking.account.domain.model.AccountType;
import java.math.BigDecimal;
import java.util.List;

record StatementAccountRow(
    Long id,
    String accountNumber,
    AccountType type,
    BigDecimal initialBalance,
    BigDecimal availableBalance,
    boolean active) {

  StatementAccount withTransactions(List<StatementTransaction> transactions) {
    return new StatementAccount(
        accountNumber, type, initialBalance, availableBalance, active, transactions);
  }
}
