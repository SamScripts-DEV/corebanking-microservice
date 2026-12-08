package com.samuelcuti.corebanking.account.infrastructure.adapter.out.persistence;

import com.samuelcuti.corebanking.account.application.port.out.StatementTransaction;
import com.samuelcuti.corebanking.account.domain.model.TransactionStatus;
import com.samuelcuti.corebanking.account.domain.model.TransactionType;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

record StatementTransactionRow(
    Long accountId,
    UUID transactionId,
    TransactionType type,
    BigDecimal amount,
    BigDecimal balanceAfter,
    Instant occurredAt,
    TransactionStatus status) {

  StatementTransaction toStatementTransaction() {
    return new StatementTransaction(transactionId, type, amount, balanceAfter, occurredAt, status);
  }
}
