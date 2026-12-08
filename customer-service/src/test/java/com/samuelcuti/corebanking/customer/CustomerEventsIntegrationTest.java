package com.samuelcuti.corebanking.customer;

import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.MARIANELA_MONTALVO_NAME;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.github.dockerjava.api.DockerClient;
import com.jayway.jsonpath.DocumentContext;
import com.jayway.jsonpath.JsonPath;
import com.samuelcuti.corebanking.customer.infrastructure.adapter.in.web.CustomerResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.PartitionInfo;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.kafka.KafkaContainer;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureRestTestClient
@Import(TestcontainersConfiguration.class)
@ExtendWith(OutputCaptureExtension.class)
class CustomerEventsIntegrationTest {

  private static final String CUSTOMERS_PATH = "/api/clientes";
  private static final String CUSTOMER_EVENTS_TOPIC = "customer-events";
  private static final int CUSTOMER_EVENTS_PARTITIONS = 3;
  private static final String CUSTOMER_CREATED = "CustomerCreated";
  private static final int FIRST_VERSION = 1;
  private static final String EARLIEST_OFFSET = "earliest";
  private static final String TYPE_PATH = "$.type";
  private static final String VERSION_PATH = "$.version";
  private static final String AGGREGATE_ID_PATH = "$.aggregateId";
  private static final String PAYLOAD_NAME_PATH = "$.payload.name";
  private static final String PAYLOAD_ACTIVE_PATH = "$.payload.active";
  private static final String OUTBOX_PUBLISHED_SQL =
      "SELECT published_at IS NOT NULL FROM outbox_event WHERE aggregate_id = ? AND event_type = ?";
  private static final Duration POLL_TIMEOUT = Duration.ofMillis(500);
  private static final Duration DELIVERY_TIMEOUT = Duration.ofSeconds(30);
  private static final Duration KAFKA_OUTAGE = Duration.ofSeconds(8);
  private static final Duration KAFKA_OUTAGE_LIMIT = Duration.ofSeconds(10);
  private static final String RELAY_KEPT_CUSTOMER_EVENT_PENDING = "of customer %s remains pending";
  private static final String TRACE_ID_PATH = "$.traceId";
  private static final String TRACE_ID_HEADER = "traceId";
  private static final String MARIANELA_MONTALVO_JSON =
      """
      {
        "name": "Marianela Montalvo",
        "gender": "FEMALE",
        "age": 30,
        "identification": "1712345675",
        "address": "Amazonas y NNUU",
        "phone": "097548965",
        "password": "5678"
      }
      """;
  private static final String JOSE_LEMA_JSON =
      """
      {
        "name": "Jose Lema",
        "gender": "MALE",
        "age": 35,
        "identification": "1002456786",
        "address": "Otavalo sn y principal",
        "phone": "098254785",
        "password": "1234"
      }
      """;

  private final RestTestClient client;
  private final JdbcClient jdbcClient;
  private final KafkaContainer kafkaContainer;

  @Autowired
  CustomerEventsIntegrationTest(
      RestTestClient client, JdbcClient jdbcClient, KafkaContainer kafkaContainer) {
    this.client = client;
    this.jdbcClient = jdbcClient;
    this.kafkaContainer = kafkaContainer;
  }

  @Test
  void customerEventsTopicIsCreatedWithThreePartitions() {
    try (KafkaConsumer<String, String> consumer = new KafkaConsumer<>(consumerProperties())) {
      List<PartitionInfo> partitions = consumer.partitionsFor(CUSTOMER_EVENTS_TOPIC);

      assertThat(partitions).hasSize(CUSTOMER_EVENTS_PARTITIONS);
    }
  }

  @Test
  void registeringMarianelaMontalvoPublishesCustomerCreatedKeyedByCustomerId() {
    UUID customerId = register(MARIANELA_MONTALVO_JSON);

    ConsumerRecord<String, String> event = awaitEventOf(customerId);
    DocumentContext envelope = JsonPath.parse(event.value());

    assertThat(event.headers().lastHeader(TRACE_ID_HEADER)).isNotNull();
    assertThat(new String(event.headers().lastHeader(TRACE_ID_HEADER).value(), UTF_8))
        .isEqualTo(envelope.read(TRACE_ID_PATH, String.class));
    assertThat(envelope.read(TYPE_PATH, String.class)).isEqualTo(CUSTOMER_CREATED);
    assertThat(envelope.read(VERSION_PATH, Integer.class)).isEqualTo(FIRST_VERSION);
    assertThat(envelope.read(AGGREGATE_ID_PATH, String.class)).isEqualTo(customerId.toString());
    assertThat(envelope.read(PAYLOAD_NAME_PATH, String.class)).isEqualTo(MARIANELA_MONTALVO_NAME);
    assertThat(envelope.read(PAYLOAD_ACTIVE_PATH, Boolean.class)).isTrue();
    await().atMost(DELIVERY_TIMEOUT).until(() -> isPublished(customerId));
  }

  @Test
  void customerCreatedStaysPendingWhileKafkaIsDownAndIsPublishedAfterRecovery(
      CapturedOutput output) {
    UUID customerId;
    DockerClient docker = DockerClientFactory.instance().client();
    docker.pauseContainerCmd(kafkaContainer.getContainerId()).exec();
    try {
      customerId = register(JOSE_LEMA_JSON);

      await().during(KAFKA_OUTAGE).atMost(KAFKA_OUTAGE_LIMIT).until(() -> !isPublished(customerId));
    } finally {
      docker.unpauseContainerCmd(kafkaContainer.getContainerId()).exec();
    }

    await().atMost(DELIVERY_TIMEOUT).until(() -> isPublished(customerId));
    assertThat(awaitEventOf(customerId).key()).isEqualTo(customerId.toString());
    assertThat(output).contains(RELAY_KEPT_CUSTOMER_EVENT_PENDING.formatted(customerId));
  }

  private UUID register(String customerJson) {
    CustomerResponse created =
        client
            .post()
            .uri(CUSTOMERS_PATH)
            .contentType(MediaType.APPLICATION_JSON)
            .body(customerJson)
            .exchange()
            .expectStatus()
            .isCreated()
            .expectBody(CustomerResponse.class)
            .returnResult()
            .getResponseBody();
    assertThat(created).isNotNull();
    return created.customerId();
  }

  private boolean isPublished(UUID customerId) {
    return jdbcClient
        .sql(OUTBOX_PUBLISHED_SQL)
        .param(customerId)
        .param(CUSTOMER_CREATED)
        .query(Boolean.class)
        .single();
  }

  private ConsumerRecord<String, String> awaitEventOf(UUID customerId) {
    try (KafkaConsumer<String, String> consumer = new KafkaConsumer<>(consumerProperties())) {
      consumer.assign(partitionsOf(consumer));
      List<ConsumerRecord<String, String>> events = new ArrayList<>();
      await()
          .pollInSameThread()
          .atMost(DELIVERY_TIMEOUT)
          .until(() -> collectEventsOf(customerId, consumer, events));
      return events.getFirst();
    }
  }

  private static boolean collectEventsOf(
      UUID customerId,
      KafkaConsumer<String, String> consumer,
      List<ConsumerRecord<String, String>> events) {
    for (ConsumerRecord<String, String> event : consumer.poll(POLL_TIMEOUT)) {
      if (customerId.toString().equals(event.key())) {
        events.add(event);
      }
    }
    return !events.isEmpty();
  }

  private static List<TopicPartition> partitionsOf(KafkaConsumer<String, String> consumer) {
    return consumer.partitionsFor(CUSTOMER_EVENTS_TOPIC).stream()
        .map(partition -> new TopicPartition(partition.topic(), partition.partition()))
        .toList();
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
}
