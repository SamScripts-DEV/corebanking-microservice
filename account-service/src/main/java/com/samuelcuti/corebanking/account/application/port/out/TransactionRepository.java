package com.samuelcuti.corebanking.account.application.port.out;

import com.samuelcuti.corebanking.account.domain.model.Transaction;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface TransactionRepository {

  Transaction save(Transaction transaction);

  Optional<String> findAccountNumberOf(UUID transactionId);

  Optional<Transaction> findByTransactionId(UUID transactionId);

  Page<Transaction> findAll(Pageable pageable);

  Page<Transaction> findAllByAccountNumber(String accountNumber, Pageable pageable);

  boolean existsByAccountNumber(String accountNumber);
}
