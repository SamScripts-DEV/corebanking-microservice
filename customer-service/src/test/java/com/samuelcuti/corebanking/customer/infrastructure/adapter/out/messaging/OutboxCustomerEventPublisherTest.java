package com.samuelcuti.corebanking.customer.infrastructure.adapter.out.messaging;

import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.MARIANELA_MONTALVO_NAME;
import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.aCustomer;
import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.aMarianelaMontalvo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import com.samuelcuti.corebanking.customer.PostgresTestcontainersConfiguration;
import com.samuelcuti.corebanking.customer.application.port.out.CustomerEventPublisher;
import com.samuelcuti.corebanking.customer.domain.model.Customer;
import io.micrometer.tracing.Span;
import io.micrometer.tracing.TraceContext;
import io.micrometer.tracing.Tracer;
import jakarta.persistence.Query;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Named;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=validate")
@ImportAutoConfiguration(JacksonAutoConfiguration.class)
@Import({PostgresTestcontainersConfiguration.class, OutboxCustomerEventPublisher.class})
class OutboxCustomerEventPublisherTest {

  private static final Instant CLOCK_INSTANT = Instant.parse("2026-12-07T15:30:00.123456789Z");
  private static final String OCCURRED_AT = "2026-12-07T15:30:00.123456Z";
  private static final String PUBLISHED_AT = "2026-12-07T15:30:05Z";
  private static final String VALID_TRACE_ID = "4bf92f3577b34da6a3ce929d0e0e4736";
  private static final String EMPTY_TRACE_ID = "";
  private static final String ALL_ZEROS_TRACE_ID = "00000000000000000000000000000000";
  private static final String CUSTOMER_CREATED = "CustomerCreated";
  private static final String CUSTOMER_UPDATED = "CustomerUpdated";
  private static final String CUSTOMER_DEACTIVATED = "CustomerDeactivated";
  private static final long INITIAL_VERSION = 1L;
  private static final String INITIAL_VERSION_AS_JSON = "1";
  private static final String ACTIVE_AS_JSON = "true";
  private static final String JSON_OBJECT = "object";
  private static final String JSON_NULL = "null";
  private static final String UNIQUE_VERSION_CONSTRAINT = "uk_outbox_event_aggregate_version";
  private static final String AGGREGATE_ID_PARAMETER = "aggregateId";
  private static final String INSTANT_PARAMETER = "instant";
  private static final String STORED_COLUMNS =
      """
      SELECT event_type, aggregate_version, occurred_at = CAST(:instant AS TIMESTAMPTZ),
             published_at IS NULL, trace_id, CAST(id AS VARCHAR) = payload ->> 'eventId'
      FROM outbox_event WHERE aggregate_id = :aggregateId
      """;
  private static final String STORED_ENVELOPE =
      """
      SELECT jsonb_typeof(payload), payload ->> 'type', payload ->> 'aggregateId',
             payload ->> 'version', payload ->> 'occurredAt', jsonb_typeof(payload -> 'traceId'),
             payload -> 'payload' ->> 'customerId', payload -> 'payload' ->> 'name',
             payload -> 'payload' ->> 'active'
      FROM outbox_event WHERE aggregate_id = :aggregateId
      """;
  private static final String STORED_TYPES =
      "SELECT event_type, payload ->> 'type' FROM outbox_event WHERE aggregate_id = :aggregateId";
  private static final String STORED_TRACE_IDS =
      "SELECT trace_id, payload ->> 'traceId' FROM outbox_event WHERE aggregate_id = :aggregateId";
  private static final String STORED_EVENT_ID =
      "SELECT CAST(id AS VARCHAR) FROM outbox_event WHERE aggregate_id = :aggregateId";
  private static final String PUBLISHED_AT_MATCHES =
      """
      SELECT published_at = CAST(:instant AS TIMESTAMPTZ)
      FROM outbox_event WHERE aggregate_id = :aggregateId
      """;

  private final CustomerEventPublisher publisher;
  private final OutboxEventRepository outboxEvents;
  private final TestEntityManager entityManager;

  @MockitoBean private Clock clock;
  @MockitoBean private Tracer tracer;

  @Autowired
  OutboxCustomerEventPublisherTest(
      CustomerEventPublisher publisher,
      OutboxEventRepository outboxEvents,
      TestEntityManager entityManager) {
    this.publisher = publisher;
    this.outboxEvents = outboxEvents;
    this.entityManager = entityManager;
  }

  @BeforeEach
  void fixClock() {
    given(clock.instant()).willReturn(CLOCK_INSTANT);
  }

  @Test
  void publishCreatedStoresPendingRowForCustomerAggregate() {
    Customer marianelaMontalvo = aMarianelaMontalvo().build();

    publisher.publishCreated(marianelaMontalvo);
    outboxEvents.flush();

    assertThat((Object[]) queryAt(STORED_COLUMNS, marianelaMontalvo, OCCURRED_AT).getSingleResult())
        .containsExactly(CUSTOMER_CREATED, INITIAL_VERSION, true, true, null, true);
  }

  @Test
  void publishCreatedStoresEnvelopeAsJsonObjectNotAsQuotedString() {
    Customer marianelaMontalvo = aMarianelaMontalvo().build();
    String customerId = marianelaMontalvo.customerId().toString();

    publisher.publishCreated(marianelaMontalvo);
    outboxEvents.flush();

    assertThat(storedRow(STORED_ENVELOPE, marianelaMontalvo))
        .containsExactly(
            JSON_OBJECT,
            CUSTOMER_CREATED,
            customerId,
            INITIAL_VERSION_AS_JSON,
            OCCURRED_AT,
            JSON_NULL,
            customerId,
            MARIANELA_MONTALVO_NAME,
            ACTIVE_AS_JSON);
  }

  @ParameterizedTest
  @MethodSource("publications")
  void eachPublicationStoresItsEventTypeInColumnAndEnvelope(
      BiConsumer<CustomerEventPublisher, Customer> publication, String expectedType) {
    Customer joseLema = aCustomer().build();

    publication.accept(publisher, joseLema);
    outboxEvents.flush();

    assertThat(storedRow(STORED_TYPES, joseLema)).containsExactly(expectedType, expectedType);
  }

  @Test
  void currentTraceIdIsStoredInColumnAndEnvelope() {
    givenCurrentTraceId(VALID_TRACE_ID);
    Customer marianelaMontalvo = aMarianelaMontalvo().build();

    publisher.publishCreated(marianelaMontalvo);
    outboxEvents.flush();

    assertThat(storedRow(STORED_TRACE_IDS, marianelaMontalvo))
        .containsExactly(VALID_TRACE_ID, VALID_TRACE_ID);
  }

  @ParameterizedTest
  @ValueSource(strings = {EMPTY_TRACE_ID, ALL_ZEROS_TRACE_ID})
  void invalidTraceIdIsStoredAsNull(String invalidTraceId) {
    givenCurrentTraceId(invalidTraceId);
    Customer marianelaMontalvo = aMarianelaMontalvo().build();

    publisher.publishCreated(marianelaMontalvo);
    outboxEvents.flush();

    assertThat(storedRow(STORED_TRACE_IDS, marianelaMontalvo)).containsOnlyNulls();
  }

  @Test
  void secondEventWithSameAggregateVersionIsRejected() {
    Customer joseLema = aCustomer().build();
    publisher.publishCreated(joseLema);
    outboxEvents.flush();
    publisher.publishUpdated(joseLema);

    Throwable thrown = catchThrowable(outboxEvents::flush);

    assertThat(thrown)
        .isInstanceOf(DataIntegrityViolationException.class)
        .rootCause()
        .hasMessageContaining(UNIQUE_VERSION_CONSTRAINT);
  }

  @Test
  void loadedEventIsNoLongerNewAndStoresItsPublicationInstant() {
    Customer marianelaMontalvo = aMarianelaMontalvo().build();
    publisher.publishCreated(marianelaMontalvo);
    outboxEvents.flush();
    entityManager.clear();
    UUID eventId =
        UUID.fromString((String) query(STORED_EVENT_ID, marianelaMontalvo).getSingleResult());
    OutboxEvent pending = outboxEvents.findById(eventId).orElseThrow();

    pending.markPublished(Instant.parse(PUBLISHED_AT));
    outboxEvents.flush();

    assertThat(pending.isNew()).isFalse();
    assertThat(queryAt(PUBLISHED_AT_MATCHES, marianelaMontalvo, PUBLISHED_AT).getSingleResult())
        .isEqualTo(true);
  }

  private void givenCurrentTraceId(String traceId) {
    Span currentSpan = mock(Span.class);
    TraceContext traceContext = mock(TraceContext.class);
    given(traceContext.traceId()).willReturn(traceId);
    given(currentSpan.context()).willReturn(traceContext);
    given(tracer.currentSpan()).willReturn(currentSpan);
  }

  private Object[] storedRow(String sql, Customer customer) {
    return (Object[]) query(sql, customer).getSingleResult();
  }

  private Query queryAt(String sql, Customer customer, String instant) {
    return query(sql, customer).setParameter(INSTANT_PARAMETER, instant);
  }

  private Query query(String sql, Customer customer) {
    return entityManager
        .getEntityManager()
        .createNativeQuery(sql)
        .setParameter(AGGREGATE_ID_PARAMETER, customer.customerId());
  }

  private static Stream<Arguments> publications() {
    return Stream.of(
        publication("publishCreated", CustomerEventPublisher::publishCreated, CUSTOMER_CREATED),
        publication("publishUpdated", CustomerEventPublisher::publishUpdated, CUSTOMER_UPDATED),
        publication(
            "publishDeactivated",
            CustomerEventPublisher::publishDeactivated,
            CUSTOMER_DEACTIVATED));
  }

  private static Arguments publication(
      String name, BiConsumer<CustomerEventPublisher, Customer> action, String expectedType) {
    return Arguments.of(Named.of(name, action), expectedType);
  }
}
