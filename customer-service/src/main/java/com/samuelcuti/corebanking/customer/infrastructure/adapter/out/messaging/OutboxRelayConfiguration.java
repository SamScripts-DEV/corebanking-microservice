package com.samuelcuti.corebanking.customer.infrastructure.adapter.out.messaging;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(OutboxProperties.class)
class OutboxRelayConfiguration {

  @Configuration(proxyBeanMethods = false)
  @EnableScheduling
  @ConditionalOnProperty(name = OutboxProperties.RELAY_ENABLED, havingValue = "true")
  static final class EnabledRelayConfiguration {

    private static final int CUSTOMER_EVENTS_PARTITIONS = 3;
    private static final int SINGLE_BROKER_REPLICAS = 1;

    @Bean
    NewTopic customerEventsTopic(OutboxProperties outboxProperties) {
      return TopicBuilder.name(outboxProperties.topic())
          .partitions(CUSTOMER_EVENTS_PARTITIONS)
          .replicas(SINGLE_BROKER_REPLICAS)
          .build();
    }
  }
}
