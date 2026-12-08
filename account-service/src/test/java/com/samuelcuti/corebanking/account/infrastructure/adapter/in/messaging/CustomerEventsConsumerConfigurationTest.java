package com.samuelcuti.corebanking.account.infrastructure.adapter.in.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.junit.jupiter.api.Named.named;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import jakarta.validation.ConstraintViolationException;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.TopicPartition;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.TransientDataAccessResourceException;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.listener.ListenerExecutionFailedException;
import org.springframework.kafka.listener.MessageListenerContainer;
import org.springframework.kafka.support.SendResult;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

@ExtendWith(MockitoExtension.class)
class CustomerEventsConsumerConfigurationTest {

  private static final String CUSTOMER_EVENTS_TOPIC = "customer-events";
  private static final String DEAD_LETTER_TOPIC = "customer-events.DLT";
  private static final int JOSE_LEMA_PARTITION = 2;
  private static final long JOSE_LEMA_OFFSET = 7L;
  private static final String JOSE_LEMA_ID = "9a3e5c1b-7d2f-4b8a-a6e4-2c1f0d9b7e35";
  private static final String JOSE_LEMA_EVENT = "{\"eventId\": ";
  private static final String LISTENER_FAILURE = "Listener method failed";
  private static final String DUPLICATED_SNAPSHOT =
      "duplicate key value violates pk_customer_snapshot";
  private static final String DATABASE_UNAVAILABLE = "connection refused";
  private static final String BROKEN_CONTRACT = "Customer event violates the contract";
  private static final String BROKEN_JSON = "{";

  @Mock private KafkaTemplate<String, String> kafkaTemplate;
  @Mock private Consumer<String, String> consumer;
  @Mock private MessageListenerContainer container;
  @Captor private ArgumentCaptor<ProducerRecord<String, String>> deadLetter;

  private DefaultErrorHandler errorHandler;

  @BeforeEach
  void createErrorHandler() {
    errorHandler =
        new CustomerEventsConsumerConfiguration()
            .customerEventsErrorHandler(
                kafkaTemplate, new CustomerEventsProperties(CUSTOMER_EVENTS_TOPIC));
  }

  @ParameterizedTest
  @MethodSource("transientFailures")
  void transientFailureIsRetriedFromTheSameOffsetWithoutDeadLettering(RuntimeException cause) {
    Throwable thrown = catchThrowable(() -> handle(cause));

    assertThat(thrown).isNotNull();
    verify(consumer)
        .seek(new TopicPartition(CUSTOMER_EVENTS_TOPIC, JOSE_LEMA_PARTITION), JOSE_LEMA_OFFSET);
    verify(kafkaTemplate, never()).send(anyDeadLetter());
  }

  @ParameterizedTest
  @MethodSource("contractFailures")
  void contractFailureGoesStraightToDeadLetterTopicOnTheSamePartition(RuntimeException cause) {
    when(kafkaTemplate.send(anyDeadLetter()))
        .thenReturn(CompletableFuture.<SendResult<String, String>>completedFuture(null));

    handle(cause);

    verify(kafkaTemplate).send(deadLetter.capture());
    assertThat(deadLetter.getValue())
        .extracting(ProducerRecord::topic, ProducerRecord::partition, ProducerRecord::key)
        .containsExactly(DEAD_LETTER_TOPIC, JOSE_LEMA_PARTITION, JOSE_LEMA_ID);
    verify(consumer, never()).seek(any(TopicPartition.class), any(Long.class));
  }

  static Stream<Arguments> transientFailures() {
    return Stream.of(
        arguments(
            named(
                "concurrent capture of the same customer",
                new DataIntegrityViolationException(DUPLICATED_SNAPSHOT))),
        arguments(
            named(
                "database unavailable",
                new TransientDataAccessResourceException(DATABASE_UNAVAILABLE))));
  }

  static Stream<Arguments> contractFailures() {
    return Stream.of(
        arguments(named("malformed JSON", malformedJsonFailure())),
        arguments(
            named(
                "envelope breaking the contract",
                new ConstraintViolationException(BROKEN_CONTRACT, Set.of()))));
  }

  private void handle(RuntimeException cause) {
    ConsumerRecord<String, String> joseLemaEvent =
        new ConsumerRecord<>(
            CUSTOMER_EVENTS_TOPIC,
            JOSE_LEMA_PARTITION,
            JOSE_LEMA_OFFSET,
            JOSE_LEMA_ID,
            JOSE_LEMA_EVENT);
    errorHandler.handleRemaining(
        new ListenerExecutionFailedException(LISTENER_FAILURE, cause),
        List.of(joseLemaEvent),
        consumer,
        container);
  }

  private static ProducerRecord<String, String> anyDeadLetter() {
    return any();
  }

  private static JacksonException malformedJsonFailure() {
    return catchThrowableOfType(
        JacksonException.class, () -> JsonMapper.builder().build().readTree(BROKEN_JSON));
  }
}
