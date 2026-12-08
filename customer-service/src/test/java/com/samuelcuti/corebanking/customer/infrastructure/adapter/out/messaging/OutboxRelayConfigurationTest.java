package com.samuelcuti.corebanking.customer.infrastructure.adapter.out.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import io.micrometer.core.instrument.binder.MeterBinder;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Clock;
import org.apache.kafka.clients.admin.NewTopic;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.validation.BindValidationException;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.ScheduledAnnotationBeanPostProcessor;
import org.springframework.transaction.PlatformTransactionManager;

class OutboxRelayConfigurationTest {

  private static final String CUSTOMER_EVENTS_TOPIC = "customer-events";
  private static final int CUSTOMER_EVENTS_PARTITIONS = 3;
  private static final short SINGLE_BROKER_REPLICATION_FACTOR = 1;
  private static final long PENDING_EVENTS = 3L;
  private static final String TOPIC_PROPERTY = "corebanking.outbox.topic=" + CUSTOMER_EVENTS_TOPIC;
  private static final String BATCH_SIZE_PROPERTY = "corebanking.outbox.batch-size=100";
  private static final String SEND_TIMEOUT_PROPERTY = "corebanking.outbox.send-timeout=PT6S";
  private static final String RELAY_INTERVAL_PROPERTY = "corebanking.outbox.relay-interval=PT1H";
  private static final String RELAY_ENABLED = OutboxProperties.RELAY_ENABLED + "=true";
  private static final String RELAY_DISABLED = OutboxProperties.RELAY_ENABLED + "=false";
  private static final String BLANK_TOPIC = "corebanking.outbox.topic= ";

  private final OutboxEventRepository outboxEvents = mock(OutboxEventRepository.class);

  private final ApplicationContextRunner contextRunner =
      new ApplicationContextRunner()
          .withUserConfiguration(OutboxRelayConfiguration.class, OutboxRelay.class)
          .withBean(OutboxEventRepository.class, () -> outboxEvents)
          .withBean(KafkaTemplate.class, () -> mock(KafkaTemplate.class))
          .withBean(PlatformTransactionManager.class, () -> mock(PlatformTransactionManager.class))
          .withBean(Clock.class, Clock::systemUTC)
          .withPropertyValues(
              TOPIC_PROPERTY, BATCH_SIZE_PROPERTY, SEND_TIMEOUT_PROPERTY, RELAY_INTERVAL_PROPERTY);

  @Test
  void enabledRelayDeclaresCustomerEventsTopicWithThreePartitionsAndOneReplicaAndSchedules() {
    contextRunner
        .withPropertyValues(RELAY_ENABLED)
        .run(context -> {
          assertThat(context)
              .hasSingleBean(OutboxRelay.class)
              .hasSingleBean(ScheduledAnnotationBeanPostProcessor.class);
          assertThat(context.getBean(NewTopic.class))
              .extracting(NewTopic::name, NewTopic::numPartitions, NewTopic::replicationFactor)
              .containsExactly(
                  CUSTOMER_EVENTS_TOPIC,
                  CUSTOMER_EVENTS_PARTITIONS,
                  SINGLE_BROKER_REPLICATION_FACTOR);
        });
  }

  @Test
  void disabledRelayDeclaresNoRelayNoTopicAndSchedulesNothing() {
    contextRunner
        .withPropertyValues(RELAY_DISABLED)
        .run(context ->
            assertThat(context)
                .doesNotHaveBean(OutboxRelay.class)
                .doesNotHaveBean(NewTopic.class)
                .doesNotHaveBean(ScheduledAnnotationBeanPostProcessor.class));
  }

  @Test
  void pendingEventsGaugeReportsUnpublishedEventCount() {
    given(outboxEvents.countByPublishedAtIsNull()).willReturn(PENDING_EVENTS);

    contextRunner
        .withPropertyValues(RELAY_DISABLED)
        .run(context -> {
          SimpleMeterRegistry registry = new SimpleMeterRegistry();
          context.getBean(MeterBinder.class).bindTo(registry);

          assertThat(registry.get(OutboxRelayConfiguration.PENDING_EVENTS_METRIC).gauge().value())
              .isEqualTo(PENDING_EVENTS);
        });
  }

  @Test
  void startupFailsWhenTopicIsBlank() {
    contextRunner
        .withPropertyValues(BLANK_TOPIC)
        .run(context ->
            assertThat(context)
                .hasFailed()
                .getFailure()
                .hasRootCauseInstanceOf(BindValidationException.class));
  }
}
