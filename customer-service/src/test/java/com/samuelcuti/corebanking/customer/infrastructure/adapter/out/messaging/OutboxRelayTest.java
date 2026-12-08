package com.samuelcuti.corebanking.customer.infrastructure.adapter.out.messaging;

import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.JOSE_LEMA_NAME;
import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.MARIANELA_MONTALVO_NAME;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.KafkaException;
import org.apache.kafka.common.errors.RecordTooLargeException;
import org.apache.kafka.common.errors.TimeoutException;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Named;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.mockito.BDDMockito.BDDMyOngoingStubbing;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;

@ExtendWith({MockitoExtension.class, OutputCaptureExtension.class})
class OutboxRelayTest {

  private static final String TOPIC = "customer-events";
  private static final int BATCH_SIZE = 100;
  private static final Duration SEND_TIMEOUT = Duration.ofMillis(50);
  private static final Instant CLOCK_INSTANT = Instant.parse("2026-12-07T15:30:05.123456789Z");
  private static final Instant PUBLISHED_AT = Instant.parse("2026-12-07T15:30:05.123456Z");
  private static final Instant OCCURRED_AT = Instant.parse("2026-12-07T15:30:00.123456Z");
  private static final UUID JOSE_LEMA_CUSTOMER_ID =
      UUID.fromString("9a3e5c1b-7d2f-4b8a-a6e4-2c1f0d9b7e35");
  private static final UUID MARIANELA_MONTALVO_CUSTOMER_ID =
      UUID.fromString("3f1c9a7e-2b4d-4e8f-9a6c-5d7b8e0f1a2c");
  private static final long INITIAL_VERSION = 1L;
  private static final long VERSION_AFTER_ONE_CHANGE = 2L;
  private static final boolean ACTIVE = true;
  private static final String VALID_TRACE_ID = "4bf92f3577b34da6a3ce929d0e0e4736";
  private static final String PAYLOAD_TEMPLATE = "{\"payload\":{\"name\":\"%s\"}}";
  private static final String BROKER_UNAVAILABLE = "broker unavailable";
  private static final String RECORD_TOO_LARGE = "record too large";
  private static final String PENDING_WARNING = "remains pending";
  private static final String BLOCKING_ERROR = "cannot be delivered and blocks the outbox";

  @Mock private OutboxEventRepository outboxEvents;
  @Mock private KafkaTemplate<String, String> kafkaTemplate;
  @Mock private PlatformTransactionManager transactionManager;
  @Mock private TransactionStatus transactionStatus;
  @Captor private ArgumentCaptor<ProducerRecord<String, String>> sentRecord;

  private OutboxRelay relay;

  @BeforeEach
  void createRelay() {
    given(transactionManager.getTransaction(any())).willReturn(transactionStatus);
    relay =
        new OutboxRelay(
            outboxEvents,
            kafkaTemplate,
            transactionManager,
            new OutboxProperties(TOPIC, BATCH_SIZE, SEND_TIMEOUT),
            Clock.fixed(CLOCK_INSTANT, ZoneOffset.UTC));
  }

  @AfterEach
  void clearInterruptFlag() {
    Thread.interrupted();
  }

  @Test
  void relayMarksEveryConfirmedEventAsPublishedAtClockInstantTruncatedToMicros() {
    OutboxEvent joseLemaCreated = joseLemaCreated();
    OutboxEvent marianelaMontalvoCreated = marianelaMontalvoCreated();
    givenPendingBatch(joseLemaCreated, marianelaMontalvoCreated);
    givenKafkaReplies().willReturn(confirmed());

    relay.relayPendingEvents();

    verify(joseLemaCreated).markPublished(PUBLISHED_AT);
    verify(marianelaMontalvoCreated).markPublished(PUBLISHED_AT);
    verify(transactionManager).commit(transactionStatus);
  }

  @Test
  void relaySendsPayloadToTopicKeyedByCustomerIdWithTraceIdHeaderInUtf8() {
    OutboxEvent marianelaMontalvoCreated = marianelaMontalvoCreated();
    givenPendingBatch(marianelaMontalvoCreated);
    givenKafkaReplies().willReturn(confirmed());

    relay.relayPendingEvents();

    verify(kafkaTemplate).send(sentRecord.capture());
    ProducerRecord<String, String> sent = sentRecord.getValue();
    assertThat(sent)
        .extracting(ProducerRecord::topic, ProducerRecord::key, ProducerRecord::value)
        .containsExactly(
            TOPIC, MARIANELA_MONTALVO_CUSTOMER_ID.toString(), marianelaMontalvoCreated.payload());
    assertThat(sent.headers().lastHeader(OutboxRelay.TRACE_ID_HEADER).value())
        .asString(StandardCharsets.UTF_8)
        .isEqualTo(VALID_TRACE_ID);
  }

  @Test
  void relaySendsRecordWithoutHeadersWhenEventHasNoTraceId() {
    givenPendingBatch(joseLemaCreated());
    givenKafkaReplies().willReturn(confirmed());

    relay.relayPendingEvents();

    verify(kafkaTemplate).send(sentRecord.capture());
    assertThat(sentRecord.getValue().headers()).isEmpty();
  }

  @Test
  void relayStopsAtFirstRejectedEventSoItAndLaterEventsStayPending() {
    OutboxEvent joseLemaCreated = joseLemaCreated();
    OutboxEvent marianelaMontalvoCreated = marianelaMontalvoCreated();
    OutboxEvent joseLemaUpdated = joseLemaUpdated();
    givenPendingBatch(joseLemaCreated, marianelaMontalvoCreated, joseLemaUpdated);
    givenKafkaReplies().willReturn(confirmed()).willReturn(rejected());

    relay.relayPendingEvents();

    verify(kafkaTemplate, times(2)).send(anyRecord());
    verify(joseLemaCreated).markPublished(PUBLISHED_AT);
    assertStillPending(marianelaMontalvoCreated, joseLemaUpdated);
    verify(transactionManager).commit(transactionStatus);
  }

  @Test
  void relayLeavesEventsPendingWhenKafkaDoesNotConfirmWithinSendTimeout() {
    OutboxEvent joseLemaCreated = joseLemaCreated();
    OutboxEvent joseLemaUpdated = joseLemaUpdated();
    givenPendingBatch(joseLemaCreated, joseLemaUpdated);
    givenKafkaReplies().willReturn(new CompletableFuture<>());

    relay.relayPendingEvents();

    verify(kafkaTemplate, times(2)).send(anyRecord());
    assertStillPending(joseLemaCreated, joseLemaUpdated);
  }

  @Test
  void relayDispatchesWholeBatchBeforeAwaitingAndMarksOnlyConfirmedEventsInOrder() {
    OutboxEvent joseLemaCreated = joseLemaCreated();
    OutboxEvent marianelaMontalvoCreated = marianelaMontalvoCreated();
    givenPendingBatch(joseLemaCreated, marianelaMontalvoCreated);
    givenKafkaReplies().willReturn(new CompletableFuture<>()).willReturn(confirmed());

    relay.relayPendingEvents();

    verify(kafkaTemplate, times(2)).send(anyRecord());
    assertStillPending(joseLemaCreated, marianelaMontalvoCreated);
  }

  @Test
  void relayReportsTransientFailureAsPendingWarning(CapturedOutput output) {
    givenPendingBatch(joseLemaCreated());
    givenKafkaReplies().willReturn(rejectedBy(new TimeoutException(BROKER_UNAVAILABLE)));

    relay.relayPendingEvents();

    assertThat(output).contains(PENDING_WARNING).doesNotContain(BLOCKING_ERROR);
  }

  @Test
  void relayReportsPermanentFailureAsBlockingError(CapturedOutput output) {
    givenPendingBatch(joseLemaCreated());
    givenKafkaReplies().willReturn(rejectedBy(new RecordTooLargeException(RECORD_TOO_LARGE)));

    relay.relayPendingEvents();

    assertThat(output).contains(BLOCKING_ERROR, RECORD_TOO_LARGE);
  }

  @ParameterizedTest
  @MethodSource("synchronousSendFailures")
  void relayLeavesEventsPendingWhenSendFailsSynchronously(RuntimeException failure) {
    OutboxEvent joseLemaCreated = joseLemaCreated();
    OutboxEvent joseLemaUpdated = joseLemaUpdated();
    givenPendingBatch(joseLemaCreated, joseLemaUpdated);
    givenKafkaReplies().willThrow(failure);

    relay.relayPendingEvents();

    verify(kafkaTemplate).send(anyRecord());
    assertStillPending(joseLemaCreated, joseLemaUpdated);
    verify(transactionManager).commit(transactionStatus);
  }

  @Test
  void relayRestoresInterruptFlagAndStopsWhenInterruptedWhileAwaitingConfirmation() {
    OutboxEvent joseLemaCreated = joseLemaCreated();
    OutboxEvent joseLemaUpdated = joseLemaUpdated();
    givenPendingBatch(joseLemaCreated, joseLemaUpdated);
    givenKafkaReplies().willAnswer(invocation -> interruptedBeforeConfirmation());

    relay.relayPendingEvents();

    assertThat(Thread.interrupted()).isTrue();
    verify(kafkaTemplate, times(2)).send(anyRecord());
    assertStillPending(joseLemaCreated, joseLemaUpdated);
  }

  @Test
  void relaySendsNothingWhenNoEventIsPending() {
    givenPendingBatch();

    relay.relayPendingEvents();

    verifyNoInteractions(kafkaTemplate);
    verify(transactionManager).commit(transactionStatus);
  }

  private void givenPendingBatch(OutboxEvent... events) {
    given(outboxEvents.lockNextUnpublishedBatch(BATCH_SIZE)).willReturn(List.of(events));
  }

  private BDDMyOngoingStubbing<CompletableFuture<SendResult<String, String>>> givenKafkaReplies() {
    return given(kafkaTemplate.send(anyRecord()));
  }

  private static void assertStillPending(OutboxEvent... events) {
    for (OutboxEvent event : events) {
      verify(event, never()).markPublished(any());
    }
  }

  private static ProducerRecord<String, String> anyRecord() {
    return any();
  }

  private static CompletableFuture<SendResult<String, String>> confirmed() {
    return CompletableFuture.completedFuture(null);
  }

  private static CompletableFuture<SendResult<String, String>> rejected() {
    return rejectedBy(new KafkaException(BROKER_UNAVAILABLE));
  }

  private static CompletableFuture<SendResult<String, String>> rejectedBy(Exception cause) {
    return CompletableFuture.failedFuture(cause);
  }

  private static CompletableFuture<SendResult<String, String>> interruptedBeforeConfirmation() {
    Thread.currentThread().interrupt();
    return new CompletableFuture<>();
  }

  private static Stream<Arguments> synchronousSendFailures() {
    return Stream.of(
        Arguments.of(Named.of("Apache KafkaException", new KafkaException(BROKER_UNAVAILABLE))),
        Arguments.of(
            Named.of(
                "Spring KafkaException",
                new org.springframework.kafka.KafkaException(BROKER_UNAVAILABLE))));
  }

  private static OutboxEvent joseLemaCreated() {
    return pendingEvent(
        CustomerEventType.CUSTOMER_CREATED,
        JOSE_LEMA_CUSTOMER_ID,
        JOSE_LEMA_NAME,
        INITIAL_VERSION,
        null);
  }

  private static OutboxEvent joseLemaUpdated() {
    return pendingEvent(
        CustomerEventType.CUSTOMER_UPDATED,
        JOSE_LEMA_CUSTOMER_ID,
        JOSE_LEMA_NAME,
        VERSION_AFTER_ONE_CHANGE,
        null);
  }

  private static OutboxEvent marianelaMontalvoCreated() {
    return pendingEvent(
        CustomerEventType.CUSTOMER_CREATED,
        MARIANELA_MONTALVO_CUSTOMER_ID,
        MARIANELA_MONTALVO_NAME,
        INITIAL_VERSION,
        VALID_TRACE_ID);
  }

  private static OutboxEvent pendingEvent(
      CustomerEventType type,
      UUID customerId,
      String name,
      long version,
      @Nullable String traceId) {
    CustomerEventEnvelope envelope =
        new CustomerEventEnvelope(
            UUID.randomUUID(),
            type.wireName(),
            customerId,
            version,
            OCCURRED_AT,
            traceId,
            new CustomerEventEnvelope.Payload(customerId, name, ACTIVE));
    return spy(OutboxEvent.pending(envelope, PAYLOAD_TEMPLATE.formatted(name)));
  }
}
