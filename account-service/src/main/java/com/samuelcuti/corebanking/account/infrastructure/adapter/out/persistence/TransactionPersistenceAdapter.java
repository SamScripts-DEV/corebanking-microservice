package com.samuelcuti.corebanking.account.infrastructure.adapter.out.persistence;

import com.samuelcuti.corebanking.account.application.port.out.TransactionRepository;
import com.samuelcuti.corebanking.account.domain.model.Transaction;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Component;

@Component
final class TransactionPersistenceAdapter implements TransactionRepository {

  private final TransactionJpaRepository transactionJpaRepository;

  TransactionPersistenceAdapter(TransactionJpaRepository transactionJpaRepository) {
    this.transactionJpaRepository = transactionJpaRepository;
  }

  @Override
  public Transaction save(Transaction transaction) {
    return transactionJpaRepository.save(transaction);
  }

  @Override
  public Optional<String> findAccountNumberOf(UUID transactionId) {
    return transactionJpaRepository.findAccountNumberByTransactionId(transactionId);
  }

  @Override
  public Optional<Transaction> findByTransactionId(UUID transactionId) {
    return transactionJpaRepository.findByTransactionId(transactionId);
  }

  @Override
  public Page<Transaction> findAll(Pageable pageable) {
    return transactionJpaRepository.findAllWithAccount(pageable);
  }

  @Override
  public Page<Transaction> findAllByAccountNumber(String accountNumber, Pageable pageable) {
    return transactionJpaRepository.findAllWithAccountByAccountNumber(accountNumber, pageable);
  }

  @Override
  public boolean existsByAccountNumber(String accountNumber) {
    return transactionJpaRepository.existsByAccountAccountNumber(accountNumber);
  }
}
