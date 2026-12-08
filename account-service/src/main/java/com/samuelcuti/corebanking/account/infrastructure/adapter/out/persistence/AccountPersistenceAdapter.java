package com.samuelcuti.corebanking.account.infrastructure.adapter.out.persistence;

import com.samuelcuti.corebanking.account.application.port.out.AccountRepository;
import com.samuelcuti.corebanking.account.domain.exception.AccountAlreadyExistsException;
import com.samuelcuti.corebanking.account.domain.exception.AccountBusyException;
import com.samuelcuti.corebanking.account.domain.model.Account;
import java.util.Optional;
import org.hibernate.exception.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Component;

@Component
final class AccountPersistenceAdapter implements AccountRepository {

  static final String LOCK_TIMEOUT_MILLIS = "2000";

  private static final Logger LOG = LoggerFactory.getLogger(AccountPersistenceAdapter.class);
  private static final String UNIQUE_ACCOUNT_NUMBER_CONSTRAINT = "uk_account_account_number";
  private static final String LOCK_NOT_ACQUIRED_LOG = "Lock not acquired for account {}: {}";

  private final AccountJpaRepository accountJpaRepository;

  AccountPersistenceAdapter(AccountJpaRepository accountJpaRepository) {
    this.accountJpaRepository = accountJpaRepository;
  }

  @Override
  public Account save(Account account) {
    try {
      return accountJpaRepository.saveAndFlush(account);
    } catch (DataIntegrityViolationException exception) {
      if (violatesUniqueAccountNumber(exception)) {
        throw new AccountAlreadyExistsException(account.accountNumber());
      }
      throw exception;
    }
  }

  @Override
  public Optional<Account> findByAccountNumber(String accountNumber) {
    return accountJpaRepository.findByAccountNumber(accountNumber);
  }

  @Override
  public Optional<Account> findLockedByAccountNumber(String accountNumber) {
    try {
      return accountJpaRepository.findLockedByAccountNumber(accountNumber);
    } catch (PessimisticLockingFailureException exception) {
      LOG.warn(LOCK_NOT_ACQUIRED_LOG, accountNumber, exception.getMostSpecificCause().getMessage());
      throw new AccountBusyException();
    }
  }

  @Override
  public boolean existsByAccountNumber(String accountNumber) {
    return accountJpaRepository.existsByAccountNumber(accountNumber);
  }

  @Override
  public Page<Account> findAll(Pageable pageable) {
    return accountJpaRepository.findAll(pageable);
  }

  private static boolean violatesUniqueAccountNumber(DataIntegrityViolationException exception) {
    return exception.getCause() instanceof ConstraintViolationException violation
        && UNIQUE_ACCOUNT_NUMBER_CONSTRAINT.equals(violation.getConstraintName());
  }
}
