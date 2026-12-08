package com.samuelcuti.corebanking.account.infrastructure.adapter.out.persistence;

import static java.util.stream.Collectors.groupingBy;
import static java.util.stream.Collectors.mapping;
import static java.util.stream.Collectors.toList;

import com.samuelcuti.corebanking.account.application.port.out.AccountStatementRepository;
import com.samuelcuti.corebanking.account.application.port.out.StatementAccount;
import com.samuelcuti.corebanking.account.application.port.out.StatementTransaction;
import com.samuelcuti.corebanking.account.domain.model.ReportPeriod;
import java.util.List;
import java.util.Map;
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
    List<StatementAccountRow> accountRows =
        accountStatementJpaRepository.findAccountRowsOf(customerId);
    if (accountRows.isEmpty()) {
      return List.of();
    }
    Map<Long, List<StatementTransaction>> transactionsByAccount =
        transactionsByAccountWithin(accountRows, period);
    return accountRows.stream()
        .map(row -> row.withTransactions(transactionsByAccount.getOrDefault(row.id(), List.of())))
        .toList();
  }

  private Map<Long, List<StatementTransaction>> transactionsByAccountWithin(
      List<StatementAccountRow> accountRows, ReportPeriod period) {
    List<Long> accountIds = accountRows.stream().map(StatementAccountRow::id).toList();
    return accountStatementJpaRepository
        .findTransactionRowsOf(accountIds, period.startInclusive(), period.endExclusive())
        .stream()
        .collect(
            groupingBy(
                StatementTransactionRow::accountId,
                mapping(StatementTransactionRow::toStatementTransaction, toList())));
  }
}
