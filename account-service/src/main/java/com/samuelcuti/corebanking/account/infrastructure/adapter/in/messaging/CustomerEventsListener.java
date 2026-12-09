package com.samuelcuti.corebanking.account.infrastructure.adapter.in.messaging;

import com.samuelcuti.corebanking.account.application.port.in.SynchronizeCustomerUseCase;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validator;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

@Component
final class CustomerEventsListener {

  static final String LISTENER_ID = "customer-snapshot-synchronizer";
  static final String TRACE_ID_HEADER = "traceId";
  static final String TRACE_ID_MDC_KEY = "traceId";
  private static final Pattern VALID_TRACE_ID = Pattern.compile("^[0-9a-f]{32}$");
  private static final Logger LOG = LoggerFactory.getLogger(CustomerEventsListener.class);
  private static final String EMPTY_EVENT_MESSAGE = "Customer event has no content";
  private static final String INVALID_EVENT_MESSAGE = "Customer event violates the contract: %s";
  private static final String VIOLATION_DELIMITER = "; ";

  private final SynchronizeCustomerUseCase synchronizeCustomerUseCase;
  private final JsonMapper jsonMapper;
  private final Validator validator;

  CustomerEventsListener(
      SynchronizeCustomerUseCase synchronizeCustomerUseCase,
      JsonMapper jsonMapper,
      Validator validator) {
    this.synchronizeCustomerUseCase = synchronizeCustomerUseCase;
    this.jsonMapper = jsonMapper;
    this.validator = validator;
  }

  @KafkaListener(
      id = LISTENER_ID,
      idIsGroup = false,
      topics = "${corebanking.customer-events.topic}")
  void onCustomerEvent(
      String message,
      @Header(name = TRACE_ID_HEADER, required = false) byte @Nullable [] traceIdHeader) {
    String traceId = traceIdOf(traceIdHeader);
    if (traceId == null) {
      synchronize(message);
      return;
    }
    try (MDC.MDCCloseable _ = MDC.putCloseable(TRACE_ID_MDC_KEY, traceId)) {
      synchronize(message);
    }
  }

  private static @Nullable String traceIdOf(byte @Nullable [] traceIdHeader) {
    if (traceIdHeader == null) {
      return null;
    }
    String traceId = new String(traceIdHeader, StandardCharsets.UTF_8);
    return VALID_TRACE_ID.matcher(traceId).matches() ? traceId : null;
  }

  private void synchronize(String message) {
    CustomerEventEnvelope envelope = readEnvelope(message);
    LOG.debug(
        "Customer event {} of type {} received for customer {} at version {}",
        envelope.eventId(),
        envelope.type(),
        envelope.aggregateId(),
        envelope.version());
    synchronizeCustomerUseCase.synchronize(envelope.toRevision());
  }

  private CustomerEventEnvelope readEnvelope(String message) {
    CustomerEventEnvelope envelope = jsonMapper.readValue(message, CustomerEventEnvelope.class);
    if (envelope == null) {
      throw new ConstraintViolationException(EMPTY_EVENT_MESSAGE, Set.of());
    }
    Set<ConstraintViolation<CustomerEventEnvelope>> violations = validator.validate(envelope);
    if (!violations.isEmpty()) {
      throw new ConstraintViolationException(
          INVALID_EVENT_MESSAGE.formatted(describe(violations)), violations);
    }
    return envelope;
  }

  private static String describe(Set<ConstraintViolation<CustomerEventEnvelope>> violations) {
    return violations.stream()
        .map(violation -> violation.getPropertyPath() + " " + violation.getMessage())
        .sorted()
        .collect(Collectors.joining(VIOLATION_DELIMITER));
  }
}
