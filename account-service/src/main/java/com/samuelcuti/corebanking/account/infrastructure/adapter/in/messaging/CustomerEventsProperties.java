package com.samuelcuti.corebanking.account.infrastructure.adapter.in.messaging;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "corebanking.customer-events")
record CustomerEventsProperties(@NotBlank String topic) {

  private static final String DEAD_LETTER_SUFFIX = ".DLT";

  String deadLetterTopic() {
    return topic + DEAD_LETTER_SUFFIX;
  }
}
