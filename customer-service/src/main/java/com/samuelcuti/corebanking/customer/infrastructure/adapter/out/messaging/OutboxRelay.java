package com.samuelcuti.corebanking.customer.infrastructure.adapter.out.messaging;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.KafkaException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Component
final class OutboxRelay {

  static final String TRACE_ID_HEADER = "traceId";
  private static final String RELAY_INTERVAL = "${corebanking.outbox.relay-interval}";
  private static final Logger LOG = LoggerFactory.getLogger(OutboxRelay.class);

  private final OutboxEventRepository outboxEventRepository;
  private final KafkaTemplate<String, String> kafkaTemplate;
  private final TransactionTemplate transactionTemplate;
  private final OutboxProperties outboxProperties;
  private final Clock clock;

  OutboxRelay(
      OutboxEventRepository outboxEventRepository,
      KafkaTemplate<String, String> kafkaTemplate,
      PlatformTransactionManager transactionManager,
      OutboxProperties outboxProperties,
      Clock clock) {
    this.outboxEventRepository = outboxEventRepository;
    this.kafkaTemplate = kafkaTemplate;
    this.transactionTemplate = new TransactionTemplate(transactionManager);
    this.outboxProperties = outboxProperties;
    this.clock = clock;
  }

  @Scheduled(fixedDelayString = RELAY_INTERVAL)
  void relayPendingEvents() {
    transactionTemplate.executeWithoutResult(transaction -> publishNextBatch());
  }

  private void publishNextBatch() {
    for (OutboxEvent event :
        outboxEventRepository.lockNextUnpublishedBatch(outboxProperties.batchSize())) {
      if (!confirmedByKafka(event)) {
        return;
      }
      event.markPublished(Instant.now(clock).truncatedTo(ChronoUnit.MICROS));
    }
  }

  private boolean confirmedByKafka(OutboxEvent event) {
    try {
      kafkaTemplate
          .send(toProducerRecord(event))
          .get(outboxProperties.sendTimeout().toMillis(), TimeUnit.MILLISECONDS);
      return true;
    } catch (ExecutionException
        | TimeoutException
        | KafkaException
        | org.springframework.kafka.KafkaException failure) {
      LOG.warn(
          "Outbox event {} of customer {} remains pending: {}",
          event.getId(),
          event.aggregateId(),
          failure.getMessage());
      return false;
    } catch (InterruptedException interruption) {
      Thread.currentThread().interrupt();
      LOG.warn("Outbox relay interrupted, event {} remains pending", event.getId());
      return false;
    }
  }

  private ProducerRecord<String, String> toProducerRecord(OutboxEvent event) {
    ProducerRecord<String, String> producerRecord =
        new ProducerRecord<>(
            outboxProperties.topic(), event.aggregateId().toString(), event.payload());
    String traceId = event.traceId();
    if (traceId != null) {
      producerRecord.headers().add(TRACE_ID_HEADER, traceId.getBytes(StandardCharsets.UTF_8));
    }
    return producerRecord;
  }
}
