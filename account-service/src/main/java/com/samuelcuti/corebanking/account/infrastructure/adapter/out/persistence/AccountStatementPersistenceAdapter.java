package com.samuelcuti.corebanking.account.infrastructure.adapter.out.persistence;

import com.samuelcuti.corebanking.account.application.port.out.AccountStatementRepository;
import com.samuelcuti.corebanking.account.domain.model.ReportPeriod;
import com.samuelcuti.corebanking.account.domain.model.StatementAccount;
import com.samuelcuti.corebanking.account.domain.model.StatementTransaction;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
final class AccountStatementPersistenceAdapter implements AccountStatementRepository {

  private final AccountStatementJpaRepository accountStatementJpaRepository;

  AccountStatementPersistenceAdapter(AccountStatementJpaRepository accountStatementJpaRepository) {
    this.accountStatementJpaRepository = accountStatementJpaRepository;
  }

  @Override
  public List<StatementAccount> findAccountsOf(UUID customerId, ReportPeriod period) {
    return accountStatementJpaRepository.findAccountRowsOf(customerId).stream()
        .map(row -> row.withTransactions(transactionsWithin(row, period)))
        .toList();
  }

  private List<StatementTransaction> transactionsWithin(
      StatementAccountRow accountRow, ReportPeriod period) {
    return accountStatementJpaRepository
        .findTransactionRowsOf(accountRow.id(), period.startInclusive(), period.endExclusive())
        .stream()
        .map(StatementTransactionRow::toStatementTransaction)
        .toList();
  }
}
