package com.samuelcuti.corebanking.account.infrastructure.adapter.in.web;

import com.samuelcuti.corebanking.account.domain.model.AccountStatement;
import com.samuelcuti.corebanking.account.domain.model.ReportPeriod;
import com.samuelcuti.corebanking.account.domain.model.StatementAccount;
import com.samuelcuti.corebanking.account.domain.model.StatementTransaction;
import com.samuelcuti.corebanking.account.infrastructure.adapter.in.web.AccountStatementResponse.CustomerResponse;
import com.samuelcuti.corebanking.account.infrastructure.adapter.in.web.AccountStatementResponse.PeriodResponse;
import com.samuelcuti.corebanking.account.infrastructure.adapter.in.web.AccountStatementResponse.StatementAccountResponse;
import com.samuelcuti.corebanking.account.infrastructure.adapter.in.web.AccountStatementResponse.StatementTransactionResponse;

final class AccountStatementWebMapper {

  private AccountStatementWebMapper() {}

  static AccountStatementResponse toResponse(AccountStatement statement) {
    return new AccountStatementResponse(
        new CustomerResponse(statement.customerId(), statement.customerName()),
        toPeriodResponse(statement.period()),
        statement.accounts().stream().map(AccountStatementWebMapper::toAccountResponse).toList());
  }

  private static PeriodResponse toPeriodResponse(ReportPeriod period) {
    return new PeriodResponse(period.from(), period.to());
  }

  private static StatementAccountResponse toAccountResponse(StatementAccount account) {
    return new StatementAccountResponse(
        account.accountNumber(),
        account.type(),
        account.initialBalance(),
        account.availableBalance(),
        account.active(),
        account.transactions().stream()
            .map(AccountStatementWebMapper::toTransactionResponse)
            .toList());
  }

  private static StatementTransactionResponse toTransactionResponse(
      StatementTransaction transaction) {
    return new StatementTransactionResponse(
        transaction.transactionId(),
        transaction.type(),
        transaction.amount(),
        transaction.balanceAfter(),
        transaction.occurredAt(),
        transaction.status());
  }
}
