package com.samuelcuti.corebanking.account.infrastructure.adapter.in.messaging;

import jakarta.validation.ConstraintViolationException;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.TopicPartition;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.ConsumerRecordRecoverer;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.support.ExponentialBackOffWithMaxRetries;
import tools.jackson.core.JacksonException;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(CustomerEventsProperties.class)
class CustomerEventsConsumerConfiguration {

  private static final Logger LOG =
      LoggerFactory.getLogger(CustomerEventsConsumerConfiguration.class);
  private static final int CUSTOMER_EVENTS_PARTITIONS = 3;
  private static final int SINGLE_BROKER_REPLICAS = 1;
  private static final int MAX_RETRIES = 10;
  private static final long INITIAL_RETRY_INTERVAL_MILLIS = 1_000L;
  private static final double RETRY_INTERVAL_MULTIPLIER = 2.0;
  private static final long MAX_RETRY_INTERVAL_MILLIS = 30_000L;

  @Bean
  NewTopic customerEventsDeadLetterTopic(CustomerEventsProperties customerEventsProperties) {
    return TopicBuilder.name(customerEventsProperties.deadLetterTopic())
        .partitions(CUSTOMER_EVENTS_PARTITIONS)
        .replicas(SINGLE_BROKER_REPLICAS)
        .build();
  }

  @Bean
  DefaultErrorHandler customerEventsErrorHandler(
      KafkaTemplate<String, String> kafkaTemplate,
      CustomerEventsProperties customerEventsProperties) {
    String deadLetterTopic = customerEventsProperties.deadLetterTopic();
    DeadLetterPublishingRecoverer deadLetterPublisher =
        new DeadLetterPublishingRecoverer(
            kafkaTemplate,
            (failedRecord, failure) ->
                new TopicPartition(deadLetterTopic, failedRecord.partition()));
    ConsumerRecordRecoverer deadLetterRecoverer =
        (failedRecord, failure) -> {
          deadLetterPublisher.accept(failedRecord, failure);
          LOG.error(
              "Customer event {}-{}@{} with key {} moved to {} after {}",
              failedRecord.topic(),
              failedRecord.partition(),
              failedRecord.offset(),
              failedRecord.key(),
              deadLetterTopic,
              NestedExceptionUtils.getMostSpecificCause(failure).getClass().getName());
        };
    DefaultErrorHandler errorHandler =
        new DefaultErrorHandler(deadLetterRecoverer, blockingRetryBackOff());
    errorHandler.addNotRetryableExceptions(
        JacksonException.class, ConstraintViolationException.class);
    return errorHandler;
  }

  private static ExponentialBackOffWithMaxRetries blockingRetryBackOff() {
    ExponentialBackOffWithMaxRetries backOff = new ExponentialBackOffWithMaxRetries(MAX_RETRIES);
    backOff.setInitialInterval(INITIAL_RETRY_INTERVAL_MILLIS);
    backOff.setMultiplier(RETRY_INTERVAL_MULTIPLIER);
    backOff.setMaxInterval(MAX_RETRY_INTERVAL_MILLIS);
    return backOff;
  }
}
