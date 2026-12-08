package com.samuelcuti.corebanking.customer.infrastructure.adapter.out.messaging;

import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

record CustomerEventEnvelope(
    UUID eventId,
    String type,
    UUID aggregateId,
    long version,
    Instant occurredAt,
    @Nullable String traceId,
    Payload payload) {

  record Payload(UUID customerId, String name, boolean active) {}
}
