package com.samuelcuti.corebanking.account.application.service;

import com.samuelcuti.corebanking.account.application.port.in.DeactivateAccountUseCase;
import com.samuelcuti.corebanking.account.application.port.in.GetAccountUseCase;
import com.samuelcuti.corebanking.account.application.port.in.ListAccountsUseCase;
import com.samuelcuti.corebanking.account.application.port.in.OpenAccountCommand;
import com.samuelcuti.corebanking.account.application.port.in.OpenAccountUseCase;
import com.samuelcuti.corebanking.account.application.port.in.ReplaceAccountCommand;
import com.samuelcuti.corebanking.account.application.port.in.ReplaceAccountUseCase;
import com.samuelcuti.corebanking.account.application.port.in.UpdateAccountCommand;
import com.samuelcuti.corebanking.account.application.port.in.UpdateAccountUseCase;
import com.samuelcuti.corebanking.account.application.port.out.AccountRepository;
import com.samuelcuti.corebanking.account.application.port.out.CustomerSnapshotRepository;
import com.samuelcuti.corebanking.account.application.port.out.TransactionRepository;
import com.samuelcuti.corebanking.account.domain.exception.AccountAlreadyExistsException;
import com.samuelcuti.corebanking.account.domain.exception.AccountNotFoundException;
import com.samuelcuti.corebanking.account.domain.exception.CustomerNotSynchronizedException;
import com.samuelcuti.corebanking.account.domain.exception.InitialBalanceLockedException;
import com.samuelcuti.corebanking.account.domain.model.Account;
import java.math.BigDecimal;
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
final class AccountService
    implements OpenAccountUseCase,
        GetAccountUseCase,
        ListAccountsUseCase,
        ReplaceAccountUseCase,
        UpdateAccountUseCase,
        DeactivateAccountUseCase {

  private final AccountRepository accountRepository;
  private final CustomerSnapshotRepository customerSnapshotRepository;
  private final TransactionRepository transactionRepository;

  AccountService(
      AccountRepository accountRepository,
      CustomerSnapshotRepository customerSnapshotRepository,
      TransactionRepository transactionRepository) {
    this.accountRepository = accountRepository;
    this.customerSnapshotRepository = customerSnapshotRepository;
    this.transactionRepository = transactionRepository;
  }

  @Override
  public Account open(OpenAccountCommand command) {
    ensureCustomerCanOpenAccounts(command.customerId());
    ensureAccountNumberAvailable(command.accountNumber());
    Account account =
        Account.open(
            command.accountNumber(),
            command.type(),
            command.initialBalance(),
            command.customerId());
    return accountRepository.save(account);
  }

  @Override
  @Transactional(readOnly = true)
  public Account get(String accountNumber) {
    return findExisting(accountNumber);
  }

  @Override
  @Transactional(readOnly = true)
  public Page<Account> list(Pageable pageable) {
    return accountRepository.findAll(pageable);
  }

  @Override
  public Account replace(ReplaceAccountCommand command) {
    Account account = findExistingLocked(command.accountNumber());
    account.changeType(command.type());
    changeInitialBalance(account, command.initialBalance());
    return accountRepository.save(account);
  }

  @Override
  public Account update(UpdateAccountCommand command) {
    if (!requestsChange(command)) {
      return findExisting(command.accountNumber());
    }
    Account account = findExistingLocked(command.accountNumber());
    if (command.type() != null) {
      account.changeType(command.type());
    }
    if (command.initialBalance() != null) {
      changeInitialBalance(account, command.initialBalance());
    }
    return accountRepository.save(account);
  }

  @Override
  public void deactivate(String accountNumber) {
    Account account = findExistingLocked(accountNumber);
    account.deactivate();
    accountRepository.save(account);
  }

  private Account findExisting(String accountNumber) {
    return accountRepository
        .findByAccountNumber(accountNumber)
        .orElseThrow(() -> new AccountNotFoundException(accountNumber));
  }

  private Account findExistingLocked(String accountNumber) {
    return accountRepository
        .findLockedByAccountNumber(accountNumber)
        .orElseThrow(() -> new AccountNotFoundException(accountNumber));
  }

  private static boolean requestsChange(UpdateAccountCommand command) {
    return command.type() != null || command.initialBalance() != null;
  }

  private void changeInitialBalance(Account account, BigDecimal requestedInitialBalance) {
    ensureInitialBalanceEditable(account, requestedInitialBalance);
    account.changeInitialBalance(requestedInitialBalance);
  }

  private void ensureInitialBalanceEditable(Account account, BigDecimal requestedInitialBalance) {
    if (account.differsFromInitialBalance(requestedInitialBalance)
        && transactionRepository.existsByAccountNumber(account.accountNumber())) {
      throw new InitialBalanceLockedException(account.accountNumber());
    }
  }

  private void ensureCustomerCanOpenAccounts(UUID customerId) {
    customerSnapshotRepository
        .findById(customerId)
        .orElseThrow(() -> new CustomerNotSynchronizedException(customerId))
        .ensureActive();
  }

  private void ensureAccountNumberAvailable(String accountNumber) {
    if (accountRepository.existsByAccountNumber(accountNumber)) {
      throw new AccountAlreadyExistsException(accountNumber);
    }
  }
}
