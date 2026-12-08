package com.samuelcuti.corebanking.account.infrastructure.adapter.in.messaging;

import com.samuelcuti.corebanking.account.application.port.in.SynchronizeCustomerUseCase;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validator;
import java.util.Set;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

@Component
final class CustomerEventsListener {

  static final String LISTENER_ID = "customer-snapshot-synchronizer";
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
  void onCustomerEvent(String message) {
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
