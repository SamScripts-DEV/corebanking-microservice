package com.samuelcuti.corebanking.account;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import jakarta.validation.ConstraintViolationException;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.header.Header;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.kafka.test.utils.ContainerTestUtils;
import org.testcontainers.kafka.KafkaContainer;
import tools.jackson.core.JacksonException;

@SpringBootTest
@ExtendWith(OutputCaptureExtension.class)
@Import({
  TestcontainersConfiguration.class,
  CustomerEventsIntegrationTest.CustomerEventsTopicConfiguration.class,
  AdjustableClockConfiguration.class
})
class CustomerEventsIntegrationTest {

  private static final String CUSTOMER_EVENTS_TOPIC = "customer-events";
  private static final String DEAD_LETTER_TOPIC = "customer-events.DLT";
  private static final int CUSTOMER_EVENTS_PARTITIONS = 3;
  private static final int SINGLE_BROKER_REPLICAS = 1;
  private static final String SYNCHRONIZER_LISTENER_ID = "customer-snapshot-synchronizer";
  private static final String CUSTOMER_CREATED = "CustomerCreated";
  private static final String CUSTOMER_UPDATED = "CustomerUpdated";
  private static final String CUSTOMER_DEACTIVATED = "CustomerDeactivated";
  private static final String JOSE_LEMA_NAME = "Jose Lema";
  private static final String JOSE_LUIS_LEMA_NAME = "Jose Luis Lema";
  private static final String MARIANELA_MONTALVO_NAME = "Marianela Montalvo";
  private static final long CREATED_VERSION = 1L;
  private static final long UPDATED_VERSION = 3L;
  private static final long DEACTIVATED_VERSION = 4L;
  private static final String MALFORMED_EVENT =
      "{\"eventId\": \"0b8e4c3a-9d2f-4a61-8e57-1c6f2a9d3b40\", \"type\": ";
  private static final String EVENT_TEMPLATE =
      """
      {
        "eventId": "%s",
        "type": "%s",
        "aggregateId": "%s",
        "version": %d,
        "occurredAt": "2026-12-07T15:30:00.123456Z",
        "traceId": "4bf92f3577b34da6a3ce929d0e0e4736",
        "payload": {
          "customerId": "%s",
          "name": "%s",
          "active": %b
        }
      }
      """;
  private static final String SNAPSHOT_SQL =
      "SELECT name, active, version, last_event_id, updated_at"
          + " FROM customer_snapshot WHERE customer_id = ?";
  private static final String NAME_COLUMN = "name";
  private static final String ACTIVE_COLUMN = "active";
  private static final String VERSION_COLUMN = "version";
  private static final String LAST_EVENT_ID_COLUMN = "last_event_id";
  private static final String UPDATED_AT_COLUMN = "updated_at";
  private static final String EARLIEST_OFFSET = "earliest";
  private static final Duration SEND_TIMEOUT = Duration.ofSeconds(10);
  private static final Duration PROCESSING_DEADLINE = Duration.ofSeconds(30);
  private static final Duration NO_RETRY_DEADLINE = Duration.ofSeconds(30);
  private static final Duration POLL_TIMEOUT = Duration.ofMillis(500);
  private static final String DEAD_LETTER_LOG_TEMPLATE = "with key %s moved to %s after";
  private static final String TRACE_ID_HEADER = "traceId";
  private static final String JOSE_LEMA_REGISTRATION_TRACE_ID = "0af7651916cd43dd8448eb211c80319c";
  private static final String SNAPSHOT_CAPTURED_LOG_TEMPLATE =
      "Customer snapshot %s captured at version %d";

  private final KafkaTemplate<String, String> kafkaTemplate;
  private final KafkaListenerEndpointRegistry listenerRegistry;
  private final JdbcClient jdbcClient;
  private final KafkaContainer kafkaContainer;

  @Autowired
  CustomerEventsIntegrationTest(
      KafkaTemplate<String, String> kafkaTemplate,
      KafkaListenerEndpointRegistry listenerRegistry,
      JdbcClient jdbcClient,
      KafkaContainer kafkaContainer) {
    this.kafkaTemplate = kafkaTemplate;
    this.listenerRegistry = listenerRegistry;
    this.jdbcClient = jdbcClient;
    this.kafkaContainer = kafkaContainer;
  }

  @BeforeEach
  void awaitCustomerEventsPartitionsAssigned() {
    ContainerTestUtils.waitForAssignment(
        listenerRegistry.getListenerContainer(SYNCHRONIZER_LISTENER_ID),
        CUSTOMER_EVENTS_PARTITIONS);
  }

  @Test
  void customerCreatedOfJoseLemaCapturesActiveSnapshot() {
    UUID joseLemaId = UUID.randomUUID();
    UUID createdEventId = UUID.randomUUID();

    publish(
        joseLemaId,
        customerEvent(
            createdEventId, CUSTOMER_CREATED, joseLemaId, CREATED_VERSION, JOSE_LEMA_NAME, true));

    assertThat(awaitSnapshotAtVersion(joseLemaId, CREATED_VERSION))
        .extracting(StoredSnapshot::name, StoredSnapshot::active, StoredSnapshot::lastEventId)
        .containsExactly(JOSE_LEMA_NAME, true, createdEventId);
  }

  @Test
  void customerCreatedWithTraceIdHeaderLogsSnapshotCaptureUnderRegistrationTrace(
      CapturedOutput output) {
    UUID joseLemaId = UUID.randomUUID();
    ProducerRecord<String, String> tracedEvent =
        new ProducerRecord<>(
            CUSTOMER_EVENTS_TOPIC,
            joseLemaId.toString(),
            customerEvent(
                UUID.randomUUID(),
                CUSTOMER_CREATED,
                joseLemaId,
                CREATED_VERSION,
                JOSE_LEMA_NAME,
                true));
    tracedEvent.headers().add(TRACE_ID_HEADER, JOSE_LEMA_REGISTRATION_TRACE_ID.getBytes(UTF_8));

    kafkaTemplate
        .send(tracedEvent)
        .orTimeout(SEND_TIMEOUT.toMillis(), TimeUnit.MILLISECONDS)
        .join();
    awaitSnapshotAtVersion(joseLemaId, CREATED_VERSION);

    assertThat(output.getOut().lines())
        .filteredOn(line -> line.contains(JOSE_LEMA_REGISTRATION_TRACE_ID))
        .anySatisfy(line ->
            assertThat(line)
                .contains(SNAPSHOT_CAPTURED_LOG_TEMPLATE.formatted(joseLemaId, CREATED_VERSION)));
  }

  @Test
  void redeliveredCustomerCreatedLeavesSnapshotUntouched() {
    UUID joseLemaId = UUID.randomUUID();
    String created =
        customerEvent(
            UUID.randomUUID(), CUSTOMER_CREATED, joseLemaId, CREATED_VERSION, JOSE_LEMA_NAME, true);
    publish(joseLemaId, created);
    StoredSnapshot captured = awaitSnapshotAtVersion(joseLemaId, CREATED_VERSION);

    int partition = publish(joseLemaId, created);
    awaitPartitionCaughtUp(partition);

    assertThat(findSnapshot(joseLemaId)).contains(captured);
  }

  @Test
  void staleCustomerCreatedAfterNewerUpdateIsIgnored() {
    UUID joseLemaId = UUID.randomUUID();
    publish(
        joseLemaId,
        customerEvent(
            UUID.randomUUID(),
            CUSTOMER_UPDATED,
            joseLemaId,
            UPDATED_VERSION,
            JOSE_LUIS_LEMA_NAME,
            true));
    StoredSnapshot updated = awaitSnapshotAtVersion(joseLemaId, UPDATED_VERSION);

    int partition =
        publish(
            joseLemaId,
            customerEvent(
                UUID.randomUUID(),
                CUSTOMER_CREATED,
                joseLemaId,
                CREATED_VERSION,
                JOSE_LEMA_NAME,
                true));
    awaitPartitionCaughtUp(partition);

    assertThat(findSnapshot(joseLemaId)).contains(updated);
  }

  @Test
  void customerDeactivatedAfterCreationMarksSnapshotInactive() {
    UUID joseLemaId = UUID.randomUUID();
    publish(
        joseLemaId,
        customerEvent(
            UUID.randomUUID(),
            CUSTOMER_CREATED,
            joseLemaId,
            CREATED_VERSION,
            JOSE_LEMA_NAME,
            true));

    publish(
        joseLemaId,
        customerEvent(
            UUID.randomUUID(),
            CUSTOMER_DEACTIVATED,
            joseLemaId,
            DEACTIVATED_VERSION,
            JOSE_LUIS_LEMA_NAME,
            false));

    assertThat(awaitSnapshotAtVersion(joseLemaId, DEACTIVATED_VERSION))
        .extracting(StoredSnapshot::name, StoredSnapshot::active)
        .containsExactly(JOSE_LUIS_LEMA_NAME, false);
  }

  @Test
  void malformedJsonGoesStraightToDeadLetterTopicAndPartitionKeepsFlowing(CapturedOutput output)
      throws ClassNotFoundException {
    UUID joseLemaId = UUID.randomUUID();
    int partition = publish(joseLemaId, MALFORMED_EVENT);
    publish(
        joseLemaId,
        customerEvent(
            UUID.randomUUID(),
            CUSTOMER_CREATED,
            joseLemaId,
            CREATED_VERSION,
            JOSE_LEMA_NAME,
            true));

    ConsumerRecord<String, String> deadLetter = awaitDeadLetterOf(joseLemaId);

    assertThat(deadLetter.value()).isEqualTo(MALFORMED_EVENT);
    assertThat(deadLetter.partition()).isEqualTo(partition);
    assertThat(JacksonException.class).isAssignableFrom(exceptionCauseOf(deadLetter));
    assertThat(awaitSnapshotAtVersion(joseLemaId, CREATED_VERSION).name())
        .isEqualTo(JOSE_LEMA_NAME);
    assertThat(output).contains(deadLetterLogOf(joseLemaId));
  }

  @Test
  void envelopeOfAnotherCustomerGoesStraightToDeadLetterTopicAndPartitionKeepsFlowing(
      CapturedOutput output) throws ClassNotFoundException {
    UUID joseLemaId = UUID.randomUUID();
    String payloadOfMarianela =
        envelope(
            UUID.randomUUID(),
            CUSTOMER_CREATED,
            joseLemaId,
            CREATED_VERSION,
            UUID.randomUUID(),
            MARIANELA_MONTALVO_NAME,
            true);
    int partition = publish(joseLemaId, payloadOfMarianela);
    publish(
        joseLemaId,
        customerEvent(
            UUID.randomUUID(),
            CUSTOMER_CREATED,
            joseLemaId,
            CREATED_VERSION,
            JOSE_LEMA_NAME,
            true));

    ConsumerRecord<String, String> deadLetter = awaitDeadLetterOf(joseLemaId);

    assertThat(deadLetter.value()).isEqualTo(payloadOfMarianela);
    assertThat(deadLetter.partition()).isEqualTo(partition);
    assertThat(ConstraintViolationException.class).isAssignableFrom(exceptionCauseOf(deadLetter));
    assertThat(awaitSnapshotAtVersion(joseLemaId, CREATED_VERSION).name())
        .isEqualTo(JOSE_LEMA_NAME);
    assertThat(output).contains(deadLetterLogOf(joseLemaId));
  }

  private static String deadLetterLogOf(UUID customerId) {
    return DEAD_LETTER_LOG_TEMPLATE.formatted(customerId, DEAD_LETTER_TOPIC);
  }

  private int publish(UUID customerId, String event) {
    return kafkaTemplate
        .send(CUSTOMER_EVENTS_TOPIC, customerId.toString(), event)
        .orTimeout(SEND_TIMEOUT.toMillis(), TimeUnit.MILLISECONDS)
        .join()
        .getRecordMetadata()
        .partition();
  }

  private void awaitPartitionCaughtUp(int partition) {
    UUID marianelaMontalvoId = UUID.randomUUID();
    kafkaTemplate
        .send(
            CUSTOMER_EVENTS_TOPIC,
            partition,
            marianelaMontalvoId.toString(),
            customerEvent(
                UUID.randomUUID(),
                CUSTOMER_CREATED,
                marianelaMontalvoId,
                CREATED_VERSION,
                MARIANELA_MONTALVO_NAME,
                true))
        .orTimeout(SEND_TIMEOUT.toMillis(), TimeUnit.MILLISECONDS)
        .join();
    awaitSnapshotAtVersion(marianelaMontalvoId, CREATED_VERSION);
  }

  private StoredSnapshot awaitSnapshotAtVersion(UUID customerId, long version) {
    await().atMost(PROCESSING_DEADLINE).until(() -> isAtVersion(customerId, version));
    return findSnapshot(customerId).orElseThrow();
  }

  private boolean isAtVersion(UUID customerId, long version) {
    return findSnapshot(customerId).filter(snapshot -> snapshot.version() == version).isPresent();
  }

  private Optional<StoredSnapshot> findSnapshot(UUID customerId) {
    return jdbcClient
        .sql(SNAPSHOT_SQL)
        .param(customerId)
        .query((row, rowNumber) ->
            new StoredSnapshot(
                row.getString(NAME_COLUMN),
                row.getBoolean(ACTIVE_COLUMN),
                row.getLong(VERSION_COLUMN),
                row.getObject(LAST_EVENT_ID_COLUMN, UUID.class),
                row.getObject(UPDATED_AT_COLUMN, OffsetDateTime.class)))
        .optional();
  }

  private ConsumerRecord<String, String> awaitDeadLetterOf(UUID customerId) {
    try (KafkaConsumer<String, String> consumer = new KafkaConsumer<>(consumerProperties())) {
      consumer.assign(deadLetterPartitionsOf(consumer));
      List<ConsumerRecord<String, String>> deadLetters = new ArrayList<>();
      await()
          .pollInSameThread()
          .atMost(NO_RETRY_DEADLINE)
          .until(() -> collectDeadLettersOf(customerId, consumer, deadLetters));
      return deadLetters.getFirst();
    }
  }

  private static boolean collectDeadLettersOf(
      UUID customerId,
      KafkaConsumer<String, String> consumer,
      List<ConsumerRecord<String, String>> deadLetters) {
    for (ConsumerRecord<String, String> deadLetter : consumer.poll(POLL_TIMEOUT)) {
      if (customerId.toString().equals(deadLetter.key())) {
        deadLetters.add(deadLetter);
      }
    }
    return !deadLetters.isEmpty();
  }

  private static List<TopicPartition> deadLetterPartitionsOf(
      KafkaConsumer<String, String> consumer) {
    return consumer.partitionsFor(DEAD_LETTER_TOPIC).stream()
        .map(partition -> new TopicPartition(partition.topic(), partition.partition()))
        .toList();
  }

  private static Class<?> exceptionCauseOf(ConsumerRecord<String, String> deadLetter)
      throws ClassNotFoundException {
    Header cause = deadLetter.headers().lastHeader(KafkaHeaders.DLT_EXCEPTION_CAUSE_FQCN);
    assertThat(cause).isNotNull();
    return Class.forName(new String(cause.value(), UTF_8));
  }

  private Map<String, Object> consumerProperties() {
    return Map.of(
        ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG,
        kafkaContainer.getBootstrapServers(),
        ConsumerConfig.AUTO_OFFSET_RESET_CONFIG,
        EARLIEST_OFFSET,
        ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG,
        StringDeserializer.class,
        ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG,
        StringDeserializer.class);
  }

  private static String customerEvent(
      UUID eventId, String type, UUID customerId, long version, String name, boolean active) {
    return envelope(eventId, type, customerId, version, customerId, name, active);
  }

  private static String envelope(
      UUID eventId,
      String type,
      UUID aggregateId,
      long version,
      UUID payloadCustomerId,
      String name,
      boolean active) {
    return EVENT_TEMPLATE.formatted(
        eventId, type, aggregateId, version, payloadCustomerId, name, active);
  }

  private record StoredSnapshot(
      String name, boolean active, long version, UUID lastEventId, OffsetDateTime updatedAt) {}

  @TestConfiguration(proxyBeanMethods = false)
  static final class CustomerEventsTopicConfiguration {

    @Bean
    NewTopic customerEventsTopic() {
      return TopicBuilder.name(CUSTOMER_EVENTS_TOPIC)
          .partitions(CUSTOMER_EVENTS_PARTITIONS)
          .replicas(SINGLE_BROKER_REPLICAS)
          .build();
    }
  }
}
