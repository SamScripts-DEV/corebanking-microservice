package com.samuelcuti.corebanking.account.infrastructure.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import com.samuelcuti.corebanking.account.PostgresTestcontainersConfiguration;
import com.samuelcuti.corebanking.account.application.port.out.CustomerSnapshotRepository;
import com.samuelcuti.corebanking.account.domain.model.CustomerRevision;
import com.samuelcuti.corebanking.account.domain.model.CustomerSnapshot;
import java.sql.SQLException;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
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
class CustomerSnapshotPersistenceAdapterTest {

  private static final UUID JOSE_LEMA_ID = UUID.fromString("9a3e5c1b-7d2f-4b8a-a6e4-2c1f0d9b7e35");
  private static final UUID MARIANELA_MONTALVO_ID =
      UUID.fromString("5c2d8e4f-1a3b-4c6d-9e8f-7a1b2c3d4e5f");
  private static final UUID UNKNOWN_CUSTOMER_ID =
      UUID.fromString("3f1c2b7e-9a4d-4e8f-b6a1-5d2c8e9f0a17");
  private static final String JOSE_LEMA_NAME = "Jose Lema";
  private static final String MARIANELA_MONTALVO_NAME = "Marianela Montalvo";
  private static final UUID CREATED_EVENT_ID =
      UUID.fromString("0b8e4c3a-9d2f-4a61-8e57-1c6f2a9d3b40");
  private static final UUID DEACTIVATED_EVENT_ID =
      UUID.fromString("1d7e9f2a-4b6c-4d8e-a0f1-3b5c7d9e2f16");
  private static final UUID MARIANELA_MONTALVO_CREATED_EVENT_ID =
      UUID.fromString("c4d2a8e6-5b1f-4c3a-9e7d-8f6b2a1c0d93");
  private static final long CREATED_VERSION = 1L;
  private static final long DEACTIVATED_VERSION = 2L;
  private static final Instant CAPTURED_AT = Instant.parse("2026-12-07T15:30:01.000001Z");
  private static final Instant APPLIED_AT = Instant.parse("2026-12-07T16:05:13.000002Z");
  private static final String PRIMARY_KEY_CONSTRAINT = "pk_customer_snapshot";
  private static final String LOCK_NOT_AVAILABLE = "55P03";
  private static final String LOCK_WITHOUT_WAITING =
      "SELECT customer_id FROM customer_snapshot WHERE customer_id = :customerId FOR UPDATE NOWAIT";
  private static final String CUSTOMER_ID_PARAMETER = "customerId";
  private static final long COMPETING_CONSUMER_TIMEOUT_SECONDS = 5L;

  private final CustomerSnapshotRepository snapshots;
  private final TestEntityManager entityManager;
  private final TransactionTemplate transactionTemplate;

  @Autowired
  CustomerSnapshotPersistenceAdapterTest(
      CustomerSnapshotRepository snapshots,
      TestEntityManager entityManager,
      PlatformTransactionManager transactionManager) {
    this.snapshots = snapshots;
    this.entityManager = entityManager;
    this.transactionTemplate = new TransactionTemplate(transactionManager);
  }

  @Test
  void addedSnapshotIsReadBackWithAllItsState() {
    snapshots.add(joseLemaCreatedSnapshot());
    entityManager.flush();
    entityManager.clear();

    CustomerSnapshot found = snapshots.findLockedById(JOSE_LEMA_ID).orElseThrow();

    assertThat(found).usingRecursiveComparison().isEqualTo(joseLemaCreatedSnapshot());
  }

  @Test
  void revisionAppliedToLoadedSnapshotIsWrittenOnFlush() {
    snapshots.add(joseLemaCreatedSnapshot());
    entityManager.flush();
    entityManager.clear();
    CustomerSnapshot loaded = snapshots.findLockedById(JOSE_LEMA_ID).orElseThrow();
    loaded.apply(joseLemaDeactivated(), APPLIED_AT);

    entityManager.flush();
    entityManager.clear();

    CustomerSnapshot reloaded = snapshots.findLockedById(JOSE_LEMA_ID).orElseThrow();
    assertThat(reloaded)
        .usingRecursiveComparison()
        .isEqualTo(CustomerSnapshot.capture(joseLemaDeactivated(), APPLIED_AT));
  }

  @Test
  void addOfSecondSnapshotForSameCustomerFailsOnFlushWithPrimaryKeyViolation() {
    snapshots.add(joseLemaCreatedSnapshot());
    entityManager.flush();
    entityManager.clear();
    snapshots.add(CustomerSnapshot.capture(joseLemaDeactivated(), APPLIED_AT));

    ConstraintViolationException violation =
        catchThrowableOfType(ConstraintViolationException.class, entityManager::flush);

    assertThat(violation)
        .extracting(ConstraintViolationException::getConstraintName)
        .isEqualTo(PRIMARY_KEY_CONSTRAINT);
  }

  @Test
  void findLockedByIdReturnsEmptyForUnknownCustomer() {
    snapshots.add(joseLemaCreatedSnapshot());
    entityManager.flush();

    Optional<CustomerSnapshot> found = snapshots.findLockedById(UNKNOWN_CUSTOMER_ID);

    assertThat(found).isEmpty();
  }

  @Test
  void findByIdReturnsStoredSnapshot() {
    snapshots.add(joseLemaCreatedSnapshot());
    entityManager.flush();
    entityManager.clear();

    CustomerSnapshot found = snapshots.findById(JOSE_LEMA_ID).orElseThrow();

    assertThat(found).usingRecursiveComparison().isEqualTo(joseLemaCreatedSnapshot());
  }

  @Test
  void findByIdReturnsEmptyForUnknownCustomer() {
    snapshots.add(joseLemaCreatedSnapshot());
    entityManager.flush();

    Optional<CustomerSnapshot> found = snapshots.findById(UNKNOWN_CUSTOMER_ID);

    assertThat(found).isEmpty();
  }

  @Test
  @Transactional(propagation = Propagation.NOT_SUPPORTED)
  void findLockedByIdKeepsTheRowLockedUntilTheTransactionEnds() {
    transactionTemplate.executeWithoutResult(status -> snapshots.add(marianelaMontalvoSnapshot()));

    Throwable competingLockFailure = competingLockFailureWhileMarianelaMontalvoIsLocked();

    assertThat(competingLockFailure)
        .rootCause()
        .isInstanceOfSatisfying(
            SQLException.class,
            cause -> assertThat(cause.getSQLState()).isEqualTo(LOCK_NOT_AVAILABLE));
  }

  private Throwable competingLockFailureWhileMarianelaMontalvoIsLocked() {
    try (ExecutorService competingConsumer = Executors.newSingleThreadExecutor()) {
      return transactionTemplate.execute(status -> {
        CustomerSnapshot locked = snapshots.findLockedById(MARIANELA_MONTALVO_ID).orElseThrow();
        Throwable failure =
            CompletableFuture.supplyAsync(
                    () -> catchThrowable(this::lockWithoutWaitingInNewTransaction),
                    competingConsumer)
                .orTimeout(COMPETING_CONSUMER_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .join();
        entityManager.remove(locked);
        return failure;
      });
    }
  }

  private void lockWithoutWaitingInNewTransaction() {
    transactionTemplate.executeWithoutResult(status ->
        entityManager
            .getEntityManager()
            .createNativeQuery(LOCK_WITHOUT_WAITING)
            .setParameter(CUSTOMER_ID_PARAMETER, MARIANELA_MONTALVO_ID)
            .getSingleResult());
  }

  private static CustomerSnapshot joseLemaCreatedSnapshot() {
    return CustomerSnapshot.capture(
        new CustomerRevision(JOSE_LEMA_ID, CREATED_VERSION, JOSE_LEMA_NAME, true, CREATED_EVENT_ID),
        CAPTURED_AT);
  }

  private static CustomerRevision joseLemaDeactivated() {
    return new CustomerRevision(
        JOSE_LEMA_ID, DEACTIVATED_VERSION, JOSE_LEMA_NAME, false, DEACTIVATED_EVENT_ID);
  }

  private static CustomerSnapshot marianelaMontalvoSnapshot() {
    return CustomerSnapshot.capture(
        new CustomerRevision(
            MARIANELA_MONTALVO_ID,
            CREATED_VERSION,
            MARIANELA_MONTALVO_NAME,
            true,
            MARIANELA_MONTALVO_CREATED_EVENT_ID),
        CAPTURED_AT);
  }
}
