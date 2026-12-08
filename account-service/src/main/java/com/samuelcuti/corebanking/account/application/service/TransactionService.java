package com.samuelcuti.corebanking.account.application.service;

import com.samuelcuti.corebanking.account.application.port.in.CorrectTransactionCommand;
import com.samuelcuti.corebanking.account.application.port.in.CorrectTransactionUseCase;
import com.samuelcuti.corebanking.account.application.port.in.GetTransactionUseCase;
import com.samuelcuti.corebanking.account.application.port.in.ListTransactionsUseCase;
import com.samuelcuti.corebanking.account.application.port.in.RegisterTransactionCommand;
import com.samuelcuti.corebanking.account.application.port.in.RegisterTransactionUseCase;
import com.samuelcuti.corebanking.account.application.port.in.ReverseTransactionUseCase;
import com.samuelcuti.corebanking.account.application.port.out.AccountRepository;
import com.samuelcuti.corebanking.account.application.port.out.CustomerSnapshotRepository;
import com.samuelcuti.corebanking.account.application.port.out.TransactionRepository;
import com.samuelcuti.corebanking.account.domain.exception.AccountNotFoundException;
import com.samuelcuti.corebanking.account.domain.exception.CustomerNotSynchronizedException;
import com.samuelcuti.corebanking.account.domain.exception.TransactionNotFoundException;
import com.samuelcuti.corebanking.account.domain.model.Account;
import com.samuelcuti.corebanking.account.domain.model.Transaction;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.springframework.context.annotation.ProxyType;
import org.springframework.context.annotation.Proxyable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Proxyable(ProxyType.INTERFACES)
@Transactional
final class TransactionService
    implements RegisterTransactionUseCase,
        GetTransactionUseCase,
        ListTransactionsUseCase,
        CorrectTransactionUseCase,
        ReverseTransactionUseCase {

  private final AccountRepository accountRepository;
  private final TransactionRepository transactionRepository;
  private final CustomerSnapshotRepository customerSnapshotRepository;
  private final Clock clock;

  TransactionService(
      AccountRepository accountRepository,
      TransactionRepository transactionRepository,
      CustomerSnapshotRepository customerSnapshotRepository,
      Clock clock) {
    this.accountRepository = accountRepository;
    this.transactionRepository = transactionRepository;
    this.customerSnapshotRepository = customerSnapshotRepository;
    this.clock = clock;
  }

  @Override
  public Transaction register(RegisterTransactionCommand command) {
    Account account = findLockedAccount(command.accountNumber());
    ensureCustomerCanOperate(account);
    Transaction transaction = account.apply(command.amount(), now());
    accountRepository.save(account);
    return transactionRepository.save(transaction);
  }

  @Override
  @Transactional(readOnly = true)
  public Transaction get(UUID transactionId) {
    return findTransaction(transactionId);
  }

  @Override
  @Transactional(readOnly = true)
  public Page<Transaction> list(Pageable pageable) {
    return transactionRepository.findAll(pageable);
  }

  @Override
  @Transactional(readOnly = true)
  public Page<Transaction> listByAccount(String accountNumber, Pageable pageable) {
    return transactionRepository.findAllByAccountNumber(accountNumber, pageable);
  }

  @Override
  public Transaction correct(CorrectTransactionCommand command) {
    Account account = lockAccountOf(command.transactionId());
    Transaction original = findTransaction(command.transactionId());
    ensureCustomerCanOperate(account);
    Instant occurredAt = now();
    transactionRepository.save(account.reverse(original, occurredAt));
    Transaction replacement = account.apply(command.amount(), occurredAt);
    accountRepository.save(account);
    return transactionRepository.save(replacement);
  }

  @Override
  public void reverse(UUID transactionId) {
    Account account = lockAccountOf(transactionId);
    Transaction original = findTransaction(transactionId);
    transactionRepository.save(account.reverse(original, now()));
    accountRepository.save(account);
  }

  private Account lockAccountOf(UUID transactionId) {
    String accountNumber =
        transactionRepository
            .findAccountNumberOf(transactionId)
            .orElseThrow(() -> new TransactionNotFoundException(transactionId));
    return findLockedAccount(accountNumber);
  }

  private Transaction findTransaction(UUID transactionId) {
    return transactionRepository
        .findByTransactionId(transactionId)
        .orElseThrow(() -> new TransactionNotFoundException(transactionId));
  }

  private Account findLockedAccount(String accountNumber) {
    return accountRepository
        .findLockedByAccountNumber(accountNumber)
        .orElseThrow(() -> new AccountNotFoundException(accountNumber));
  }

  private void ensureCustomerCanOperate(Account account) {
    UUID customerId = account.customerId();
    customerSnapshotRepository
        .findById(customerId)
        .orElseThrow(() -> new CustomerNotSynchronizedException(customerId))
        .ensureActive();
  }

  private Instant now() {
    return Instant.now(clock).truncatedTo(ChronoUnit.MICROS);
  }
}
