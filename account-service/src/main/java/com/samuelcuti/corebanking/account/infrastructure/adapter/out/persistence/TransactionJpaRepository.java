package com.samuelcuti.corebanking.account.infrastructure.adapter.out.persistence;

import com.samuelcuti.corebanking.account.domain.model.Transaction;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface TransactionJpaRepository extends JpaRepository<Transaction, Long> {

  @Query("select t from Transaction t join fetch t.account where t.transactionId = ?1")
  Optional<Transaction> findByTransactionId(UUID transactionId);

  @Query("select t.account.accountNumber from Transaction t where t.transactionId = ?1")
  Optional<String> findAccountNumberByTransactionId(UUID transactionId);

  boolean existsByAccountAccountNumber(String accountNumber);

  @Query(
      value = "select t from Transaction t join fetch t.account",
      countQuery = "select count(t) from Transaction t")
  Page<Transaction> findAllWithAccount(Pageable pageable);

  @Query(
      value = "select t from Transaction t join fetch t.account a where a.accountNumber = ?1",
      countQuery = "select count(t) from Transaction t where t.account.accountNumber = ?1")
  Page<Transaction> findAllWithAccountByAccountNumber(String accountNumber, Pageable pageable);
}
