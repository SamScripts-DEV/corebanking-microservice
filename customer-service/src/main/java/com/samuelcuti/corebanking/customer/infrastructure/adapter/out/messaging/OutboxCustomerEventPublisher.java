package com.samuelcuti.corebanking.customer.infrastructure.adapter.out.messaging;

import com.samuelcuti.corebanking.customer.application.port.out.CustomerEventPublisher;
import com.samuelcuti.corebanking.customer.domain.model.Customer;
import io.micrometer.tracing.Span;
import io.micrometer.tracing.Tracer;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

@Component
final class OutboxCustomerEventPublisher implements CustomerEventPublisher {

  private static final Pattern VALID_TRACE_ID = Pattern.compile("^(?!0{32}$)[0-9a-f]{32}$");

  private final OutboxEventRepository outboxEventRepository;
  private final JsonMapper jsonMapper;
  private final Tracer tracer;
  private final Clock clock;

  OutboxCustomerEventPublisher(
      OutboxEventRepository outboxEventRepository,
      JsonMapper jsonMapper,
      Tracer tracer,
      Clock clock) {
    this.outboxEventRepository = outboxEventRepository;
    this.jsonMapper = jsonMapper;
    this.tracer = tracer;
    this.clock = clock;
  }

  @Override
  public void publishCreated(Customer customer) {
    appendToOutbox(CustomerEventType.CUSTOMER_CREATED, customer);
  }

  @Override
  public void publishUpdated(Customer customer) {
    appendToOutbox(CustomerEventType.CUSTOMER_UPDATED, customer);
  }

  @Override
  public void publishDeactivated(Customer customer) {
    appendToOutbox(CustomerEventType.CUSTOMER_DEACTIVATED, customer);
  }

  private void appendToOutbox(CustomerEventType type, Customer customer) {
    CustomerEventEnvelope envelope =
        new CustomerEventEnvelope(
            UUID.randomUUID(),
            type.wireName(),
            customer.customerId(),
            customer.version(),
            Instant.now(clock).truncatedTo(ChronoUnit.MICROS),
            currentTraceId(),
            new CustomerEventEnvelope.Payload(
                customer.customerId(), customer.name(), customer.active()));
    outboxEventRepository.save(
        OutboxEvent.pending(envelope, jsonMapper.writeValueAsString(envelope)));
  }

  private @Nullable String currentTraceId() {
    Span currentSpan = tracer.currentSpan();
    if (currentSpan == null) {
      return null;
    }
    String traceId = currentSpan.context().traceId();
    return VALID_TRACE_ID.matcher(traceId).matches() ? traceId : null;
  }
}
