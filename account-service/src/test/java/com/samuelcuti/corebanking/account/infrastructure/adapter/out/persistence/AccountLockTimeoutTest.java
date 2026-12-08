package com.samuelcuti.corebanking.account.infrastructure.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import com.samuelcuti.corebanking.account.PostgresTestcontainersConfiguration;
import com.samuelcuti.corebanking.account.application.port.out.AccountRepository;
import com.samuelcuti.corebanking.account.domain.exception.AccountBusyException;
import com.samuelcuti.corebanking.account.domain.model.Account;
import com.samuelcuti.corebanking.account.domain.model.AccountType;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=validate")
@Import({
  PostgresTestcontainersConfiguration.class,
  AccountPersistenceAdapter.class,
  AccountStatementPersistenceAdapter.class,
  CustomerSnapshotPersistenceAdapter.class,
  TransactionPersistenceAdapter.class
})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@ExtendWith(OutputCaptureExtension.class)
class AccountLockTimeoutTest {

  private static final UUID JOSE_LEMA_ID = UUID.fromString("9a3e5c1b-7d2f-4b8a-a6e4-2c1f0d9b7e35");
  private static final String JOSE_LEMA_SAVINGS_NUMBER = "478758";
  private static final BigDecimal JOSE_LEMA_INITIAL_BALANCE = new BigDecimal("2000");
  private static final Duration LOCK_TIMEOUT =
      Duration.ofMillis(Long.parseLong(AccountPersistenceAdapter.LOCK_TIMEOUT_MILLIS));
  private static final Duration TIMER_TOLERANCE = Duration.ofMillis(100);
  private static final Duration MAXIMUM_WAIT = Duration.ofSeconds(10);
  private static final long COMPETING_REQUEST_TIMEOUT_SECONDS = 15L;
  private static final String ACCOUNT_BUSY_CODE = "ACCOUNT_BUSY";
  private static final String LOCK_ACCOUNT =
      "SELECT id FROM account WHERE account_number = :accountNumber FOR UPDATE";
  private static final String DELETE_ACCOUNTS = "DELETE FROM account";
  private static final String ACCOUNT_NUMBER_PARAMETER = "accountNumber";
  private static final String LOCK_NOT_ACQUIRED_LOG = "Lock not acquired for account 478758";
  private static final String POSTGRES_LOCK_TIMEOUT_CAUSE = "lock timeout";

  private final AccountRepository accounts;
  private final TestEntityManager entityManager;
  private final TransactionTemplate transactionTemplate;

  @Autowired
  AccountLockTimeoutTest(
      AccountRepository accounts,
      TestEntityManager entityManager,
      PlatformTransactionManager transactionManager) {
    this.accounts = accounts;
    this.entityManager = entityManager;
    this.transactionTemplate = new TransactionTemplate(transactionManager);
  }

  @AfterEach
  void deleteCommittedAccounts() {
    transactionTemplate.executeWithoutResult(status ->
        entityManager.getEntityManager().createNativeQuery(DELETE_ACCOUNTS).executeUpdate());
  }

  @Test
  void findLockedByAccountNumberFailsWithAccountBusyWhenLockIsHeldBeyondTimeout(
      CapturedOutput output) {
    transactionTemplate.executeWithoutResult(status -> accounts.save(joseLemaSavings()));

    LockAttempt attempt = lockAttemptWhileJoseLemaSavingsIsHeld();

    assertThat(attempt.failure())
        .isExactlyInstanceOf(AccountBusyException.class)
        .hasMessage(ACCOUNT_BUSY_CODE);
    assertThat(attempt.waited()).isBetween(LOCK_TIMEOUT.minus(TIMER_TOLERANCE), MAXIMUM_WAIT);
    assertThat(output.getOut()).contains(LOCK_NOT_ACQUIRED_LOG, POSTGRES_LOCK_TIMEOUT_CAUSE);
  }

  private LockAttempt lockAttemptWhileJoseLemaSavingsIsHeld() {
    try (ExecutorService competingRequest = Executors.newSingleThreadExecutor()) {
      return transactionTemplate.execute(status -> {
        holdJoseLemaSavingsLock();
        return CompletableFuture.supplyAsync(this::lockAttemptInNewTransaction, competingRequest)
            .orTimeout(COMPETING_REQUEST_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .join();
      });
    }
  }

  private void holdJoseLemaSavingsLock() {
    entityManager
        .getEntityManager()
        .createNativeQuery(LOCK_ACCOUNT)
        .setParameter(ACCOUNT_NUMBER_PARAMETER, JOSE_LEMA_SAVINGS_NUMBER)
        .getSingleResult();
  }

  private LockAttempt lockAttemptInNewTransaction() {
    long startedAt = System.nanoTime();
    Throwable failure =
        catchThrowable(() ->
            transactionTemplate.executeWithoutResult(
                status -> accounts.findLockedByAccountNumber(JOSE_LEMA_SAVINGS_NUMBER)));
    return new LockAttempt(failure, Duration.ofNanos(System.nanoTime() - startedAt));
  }

  private static Account joseLemaSavings() {
    return Account.open(
        JOSE_LEMA_SAVINGS_NUMBER, AccountType.SAVINGS, JOSE_LEMA_INITIAL_BALANCE, JOSE_LEMA_ID);
  }

  private record LockAttempt(Throwable failure, Duration waited) {}
}
