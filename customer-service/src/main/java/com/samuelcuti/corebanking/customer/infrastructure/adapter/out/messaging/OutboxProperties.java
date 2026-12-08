package com.samuelcuti.corebanking.customer.infrastructure.adapter.out.messaging;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "corebanking.outbox")
record OutboxProperties(
    @NotBlank String topic, @Positive int batchSize, @NotNull Duration sendTimeout) {

  static final String RELAY_ENABLED = "corebanking.outbox.relay-enabled";
}
