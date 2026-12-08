package com.samuelcuti.corebanking.customer.infrastructure.adapter.out.messaging;

import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.MARIANELA_MONTALVO_NAME;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class OutboxEventTest {

  private static final UUID MARIANELA_MONTALVO_CUSTOMER_ID =
      UUID.fromString("3f1c9a7e-2b4d-4e8f-9a6c-5d7b8e0f1a2c");
  private static final UUID FIRST_EVENT_ID =
      UUID.fromString("0b8e4c3a-9d2f-4a61-8e57-1c6f2a9d3b40");
  private static final UUID SECOND_EVENT_ID =
      UUID.fromString("7d5a1f9c-3e8b-4c26-b0d4-9a2e6f1c8b53");
  private static final long INITIAL_VERSION = 1L;
  private static final boolean ACTIVE = true;
  private static final Instant OCCURRED_AT = Instant.parse("2026-12-07T15:30:00.123456Z");
  private static final String SERIALIZED_ENVELOPE = "{}";

  @Test
  void pendingEventIsNewSoItIsInsertedWithoutPriorSelect() {
    OutboxEvent event = pendingEvent(FIRST_EVENT_ID);

    boolean isNew = event.isNew();

    assertThat(isNew).isTrue();
  }

  @Test
  void eventIsNoLongerNewOncePersisted() {
    OutboxEvent event = pendingEvent(FIRST_EVENT_ID);

    event.markPersisted();

    assertThat(event.isNew()).isFalse();
  }

  @Test
  void eventsWithSameEventIdAreEqual() {
    OutboxEvent event = pendingEvent(FIRST_EVENT_ID);
    OutboxEvent sameEvent = pendingEvent(FIRST_EVENT_ID);

    assertThat(event).isEqualTo(sameEvent);
  }

  @Test
  void eventsWithDifferentEventIdsAreNotEqual() {
    OutboxEvent event = pendingEvent(FIRST_EVENT_ID);
    OutboxEvent otherEvent = pendingEvent(SECOND_EVENT_ID);

    assertThat(event).isNotEqualTo(otherEvent);
  }

  @Test
  void eventWithoutIdIsEqualOnlyToItself() {
    OutboxEvent unidentified = new OutboxEvent();
    OutboxEvent sameReference = unidentified;

    boolean equalToItself = unidentified.equals(sameReference);

    assertThat(equalToItself).isTrue();
    assertThat(unidentified).isNotEqualTo(new OutboxEvent());
  }

  @Test
  void eventIsNotEqualToItsEventIdAlone() {
    OutboxEvent event = pendingEvent(FIRST_EVENT_ID);

    assertThat(event).isNotEqualTo(FIRST_EVENT_ID);
  }

  @Test
  void hashCodeDoesNotDependOnIdSoItSurvivesPersistence() {
    OutboxEvent event = pendingEvent(FIRST_EVENT_ID);

    assertThat(event)
        .hasSameHashCodeAs(pendingEvent(SECOND_EVENT_ID))
        .hasSameHashCodeAs(new OutboxEvent());
  }

  private static OutboxEvent pendingEvent(UUID eventId) {
    CustomerEventEnvelope envelope =
        new CustomerEventEnvelope(
            eventId,
            CustomerEventType.CUSTOMER_CREATED.wireName(),
            MARIANELA_MONTALVO_CUSTOMER_ID,
            INITIAL_VERSION,
            OCCURRED_AT,
            null,
            new CustomerEventEnvelope.Payload(
                MARIANELA_MONTALVO_CUSTOMER_ID, MARIANELA_MONTALVO_NAME, ACTIVE));
    return OutboxEvent.pending(envelope, SERIALIZED_ENVELOPE);
  }
}
