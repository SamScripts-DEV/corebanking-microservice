package com.samuelcuti.corebanking.account.infrastructure.adapter.in.web;

import com.samuelcuti.corebanking.account.domain.model.AccountType;
import com.samuelcuti.corebanking.account.domain.model.TransactionStatus;
import com.samuelcuti.corebanking.account.domain.model.TransactionType;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record AccountStatementResponse(
    CustomerResponse customer, PeriodResponse period, List<StatementAccountResponse> accounts) {

  public record CustomerResponse(UUID customerId, String name) {}

  public record PeriodResponse(LocalDate from, LocalDate to) {}

  public record StatementAccountResponse(
      String accountNumber,
      AccountType type,
      BigDecimal initialBalance,
      BigDecimal availableBalance,
      boolean active,
      List<StatementTransactionResponse> transactions) {}

  public record StatementTransactionResponse(
      UUID transactionId,
      TransactionType type,
      BigDecimal amount,
      BigDecimal balanceAfter,
      Instant occurredAt,
      TransactionStatus status) {}
}
