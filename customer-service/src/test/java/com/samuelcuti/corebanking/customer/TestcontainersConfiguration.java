package com.samuelcuti.corebanking.customer;

import java.time.Duration;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.utility.DockerImageName;

@TestConfiguration(proxyBeanMethods = false)
@Import(PostgresTestcontainersConfiguration.class)
final class TestcontainersConfiguration {

  private static final DockerImageName KAFKA_IMAGE = DockerImageName.parse("apache/kafka:4.2.2");
  private static final Duration KAFKA_STARTUP_TIMEOUT = Duration.ofMinutes(3);

  @Bean
  @ServiceConnection
  KafkaContainer kafkaContainer() {
    return new KafkaContainer(KAFKA_IMAGE).withStartupTimeout(KAFKA_STARTUP_TIMEOUT);
  }
}
