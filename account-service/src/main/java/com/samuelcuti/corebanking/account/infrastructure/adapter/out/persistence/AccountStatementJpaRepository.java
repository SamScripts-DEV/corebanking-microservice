package com.samuelcuti.corebanking.account.infrastructure.adapter.out.persistence;

import com.samuelcuti.corebanking.account.domain.model.Account;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

interface AccountStatementJpaRepository extends Repository<Account, Long> {

  @Query(
      """
      select new com.samuelcuti.corebanking.account.infrastructure.adapter.out.persistence.StatementAccountRow(
          a.id, a.accountNumber, a.type, a.initialBalance, a.availableBalance, a.active)
      from Account a
      where a.customerId = :customerId
      order by length(a.accountNumber), a.accountNumber
      """)
  List<StatementAccountRow> findAccountRowsOf(UUID customerId);

  @Query(
      """
      select new com.samuelcuti.corebanking.account.infrastructure.adapter.out.persistence.StatementTransactionRow(
          t.transactionId, t.type, t.amount, t.balanceAfter, t.occurredAt, t.status)
      from Transaction t
      where t.account.id = :accountId
        and t.occurredAt >= :start
        and t.occurredAt < :end
      order by t.occurredAt, t.id
      """)
  List<StatementTransactionRow> findTransactionRowsOf(Long accountId, Instant start, Instant end);
}
