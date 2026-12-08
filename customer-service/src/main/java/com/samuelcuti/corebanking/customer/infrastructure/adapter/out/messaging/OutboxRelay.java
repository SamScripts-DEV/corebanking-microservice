package com.samuelcuti.corebanking.customer.infrastructure.adapter.out.messaging;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.KafkaException;
import org.apache.kafka.common.errors.RetriableException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Component
@ConditionalOnProperty(name = OutboxProperties.RELAY_ENABLED, havingValue = "true")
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
    List<Delivery> deliveries =
        dispatch(outboxEventRepository.lockNextUnpublishedBatch(outboxProperties.batchSize()));
    long deadline = System.nanoTime() + outboxProperties.sendTimeout().toNanos();
    for (Delivery delivery : deliveries) {
      if (!confirmedBefore(deadline, delivery)) {
        return;
      }
      delivery.event().markPublished(Instant.now(clock).truncatedTo(ChronoUnit.MICROS));
    }
  }

  private List<Delivery> dispatch(List<OutboxEvent> batch) {
    List<Delivery> deliveries = new ArrayList<>();
    for (OutboxEvent event : batch) {
      try {
        CompletableFuture<?> acknowledgement = kafkaTemplate.send(toProducerRecord(event));
        deliveries.add(new Delivery(event, acknowledgement));
        if (acknowledgement.isCompletedExceptionally()) {
          return deliveries;
        }
      } catch (KafkaException | org.springframework.kafka.KafkaException failure) {
        reportPending(event, failure);
        return deliveries;
      }
    }
    return deliveries;
  }

  private boolean confirmedBefore(long deadline, Delivery delivery) {
    try {
      delivery
          .acknowledgement()
          .get(Math.max(0, deadline - System.nanoTime()), TimeUnit.NANOSECONDS);
      return true;
    } catch (ExecutionException | TimeoutException failure) {
      reportPending(delivery.event(), failure);
      return false;
    } catch (InterruptedException interruption) {
      Thread.currentThread().interrupt();
      LOG.warn("Outbox relay interrupted, event {} remains pending", delivery.event().getId());
      return false;
    }
  }

  private static void reportPending(OutboxEvent event, Exception failure) {
    Throwable cause = NestedExceptionUtils.getMostSpecificCause(failure);
    if (isTransient(failure, cause)) {
      LOG.warn(
          "Outbox event {} of customer {} remains pending: {}",
          event.getId(),
          event.aggregateId(),
          cause.toString());
    } else {
      LOG.error(
          "Outbox event {} of customer {} cannot be delivered and blocks the outbox: {}",
          event.getId(),
          event.aggregateId(),
          cause.toString());
    }
  }

  private static boolean isTransient(Exception failure, Throwable cause) {
    return failure instanceof TimeoutException || cause instanceof RetriableException;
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

  private record Delivery(OutboxEvent event, CompletableFuture<?> acknowledgement) {}
}
