package com.samuelcuti.corebanking.customer.infrastructure.adapter.out.messaging;

import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.JOSE_LEMA_NAME;
import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.MARIANELA_MONTALVO_NAME;
import static org.assertj.core.api.Assertions.assertThat;

import com.samuelcuti.corebanking.customer.PostgresTestcontainersConfiguration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=validate")
@Import(PostgresTestcontainersConfiguration.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class OutboxEventRepositoryTest {

  private static final UUID JOSE_LEMA_CUSTOMER_ID =
      UUID.fromString("9a3e5c1b-7d2f-4b8a-a6e4-2c1f0d9b7e35");
  private static final UUID MARIANELA_MONTALVO_CUSTOMER_ID =
      UUID.fromString("3f1c9a7e-2b4d-4e8f-9a6c-5d7b8e0f1a2c");
  private static final UUID MARIANELA_MONTALVO_CREATED_ID =
      UUID.fromString("c4d2a8e6-5b1f-4c3a-9e7d-8f6b2a1c0d93");
  private static final UUID JOSE_LEMA_CREATED_ID =
      UUID.fromString("f6c1e2d3-8a4b-4f5c-b9d6-7e3a1c2b0f84");
  private static final UUID JOSE_LEMA_UPDATED_ID =
      UUID.fromString("a2b4c6d8-1e3f-4a5b-8c7d-9e0f1a2b3c45");
  private static final UUID JOSE_LEMA_DEACTIVATED_ID =
      UUID.fromString("1d7e9f2a-4b6c-4d8e-a0f1-3b5c7d9e2f16");
  private static final long INITIAL_VERSION = 1L;
  private static final long VERSION_AFTER_ONE_CHANGE = 2L;
  private static final long VERSION_AFTER_TWO_CHANGES = 3L;
  private static final Instant OCCURRED_AT = Instant.parse("2026-12-07T15:30:00.123456Z");
  private static final Instant PUBLISHED_AT = Instant.parse("2026-12-07T15:30:05.123456Z");
  private static final String SERIALIZED_ENVELOPE = "{}";
  private static final int ONE_EVENT = 1;
  private static final int TWO_EVENTS = 2;
  private static final int WHOLE_BATCH = 100;
  private static final long JOSE_LEMA_PENDING_EVENTS = 3L;
  private static final long COMPETING_RELAY_TIMEOUT_SECONDS = 5L;

  private final OutboxEventRepository outboxEvents;
  private final TransactionTemplate transactionTemplate;

  @Autowired
  OutboxEventRepositoryTest(
      OutboxEventRepository outboxEvents, PlatformTransactionManager transactionManager) {
    this.outboxEvents = outboxEvents;
    this.transactionTemplate = new TransactionTemplate(transactionManager);
  }

  @AfterEach
  void removeCommittedEvents() {
    outboxEvents.deleteAllInBatch();
  }

  @Test
  void lockNextUnpublishedBatchReturnsOnlyPendingEventsInInsertionOrderUpToBatchSize() {
    outboxEvents.saveAll(
        List.of(
            marianelaMontalvoCreatedAndPublished(),
            joseLemaEvent(
                JOSE_LEMA_CREATED_ID, CustomerEventType.CUSTOMER_CREATED, INITIAL_VERSION),
            joseLemaEvent(
                JOSE_LEMA_UPDATED_ID, CustomerEventType.CUSTOMER_UPDATED, VERSION_AFTER_ONE_CHANGE),
            joseLemaEvent(
                JOSE_LEMA_DEACTIVATED_ID,
                CustomerEventType.CUSTOMER_DEACTIVATED,
                VERSION_AFTER_TWO_CHANGES)));

    List<UUID> locked = lockedIdsInNewTransaction(TWO_EVENTS);

    assertThat(locked).containsExactly(JOSE_LEMA_CREATED_ID, JOSE_LEMA_UPDATED_ID);
    assertThat(outboxEvents.countByPublishedAtIsNull()).isEqualTo(JOSE_LEMA_PENDING_EVENTS);
  }

  @Test
  void lockNextUnpublishedBatchSkipsEventsLockedByAnotherRelay() {
    outboxEvents.saveAll(
        List.of(
            joseLemaEvent(
                JOSE_LEMA_CREATED_ID, CustomerEventType.CUSTOMER_CREATED, INITIAL_VERSION),
            joseLemaEvent(
                JOSE_LEMA_UPDATED_ID, CustomerEventType.CUSTOMER_UPDATED, VERSION_AFTER_ONE_CHANGE),
            joseLemaEvent(
                JOSE_LEMA_DEACTIVATED_ID,
                CustomerEventType.CUSTOMER_DEACTIVATED,
                VERSION_AFTER_TWO_CHANGES)));

    List<UUID> lockedByCompetingRelay = idsLockedByCompetingRelayWhileFirstEventIsHeld();

    assertThat(lockedByCompetingRelay)
        .containsExactly(JOSE_LEMA_UPDATED_ID, JOSE_LEMA_DEACTIVATED_ID);
  }

  private List<UUID> idsLockedByCompetingRelayWhileFirstEventIsHeld() {
    try (ExecutorService competingRelay = Executors.newSingleThreadExecutor()) {
      return transactionTemplate.execute(status -> {
        outboxEvents.lockNextUnpublishedBatch(ONE_EVENT);
        return CompletableFuture.supplyAsync(
                () -> lockedIdsInNewTransaction(WHOLE_BATCH), competingRelay)
            .orTimeout(COMPETING_RELAY_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .join();
      });
    }
  }

  private List<UUID> lockedIdsInNewTransaction(int batchSize) {
    return transactionTemplate.execute(status ->
        outboxEvents.lockNextUnpublishedBatch(batchSize).stream().map(OutboxEvent::getId).toList());
  }

  private static OutboxEvent marianelaMontalvoCreatedAndPublished() {
    OutboxEvent published =
        pendingEvent(
            MARIANELA_MONTALVO_CREATED_ID,
            CustomerEventType.CUSTOMER_CREATED,
            MARIANELA_MONTALVO_CUSTOMER_ID,
            MARIANELA_MONTALVO_NAME,
            INITIAL_VERSION);
    published.markPublished(PUBLISHED_AT);
    return published;
  }

  private static OutboxEvent joseLemaEvent(UUID eventId, CustomerEventType type, long version) {
    return pendingEvent(eventId, type, JOSE_LEMA_CUSTOMER_ID, JOSE_LEMA_NAME, version);
  }

  private static OutboxEvent pendingEvent(
      UUID eventId, CustomerEventType type, UUID customerId, String name, long version) {
    CustomerEventEnvelope envelope =
        new CustomerEventEnvelope(
            eventId,
            type.wireName(),
            customerId,
            version,
            OCCURRED_AT,
            null,
            new CustomerEventEnvelope.Payload(customerId, name, true));
    return OutboxEvent.pending(envelope, SERIALIZED_ENVELOPE);
  }
}
