package com.samuelcuti.corebanking.account.infrastructure.adapter.in.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;

import com.samuelcuti.corebanking.account.application.port.in.SynchronizeCustomerUseCase;
import com.samuelcuti.corebanking.account.domain.model.CustomerRevision;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

@ExtendWith(MockitoExtension.class)
class CustomerEventsListenerTest {

  private static final UUID JOSE_LEMA_ID = UUID.fromString("9a3e5c1b-7d2f-4b8a-a6e4-2c1f0d9b7e35");
  private static final UUID CREATED_EVENT_ID =
      UUID.fromString("0b8e4c3a-9d2f-4a61-8e57-1c6f2a9d3b40");
  private static final UUID DEACTIVATED_EVENT_ID =
      UUID.fromString("1d7e9f2a-4b6c-4d8e-a0f1-3b5c7d9e2f16");
  private static final String JOSE_LEMA_NAME = "Jose Lema";
  private static final String JOSE_LUIS_LEMA_NAME = "Jose Luis Lema";
  private static final long CREATED_VERSION = 1L;
  private static final long DEACTIVATED_VERSION = 4L;
  private static final String JSON_NULL = "null";
  private static final String EMPTY_EVENT_MESSAGE = "Customer event has no content";
  private static final String CONTRACT_VIOLATION_PREFIX = "Customer event violates the contract: ";
  private static final String NAME_PROPERTY = "payload.name";
  private static final String PAYLOAD_OF_AGGREGATE_PROPERTY = "payloadOfAggregate";
  private static final String VIOLATION_DELIMITER = "; ";
  private static final int BROKEN_RULES = 2;
  private static final String MALFORMED_EVENT =
      "{\"eventId\": \"0b8e4c3a-9d2f-4a61-8e57-1c6f2a9d3b40\", \"type\": ";
  private static final String JOSE_LEMA_CREATED_EVENT =
      """
      {
        "eventId": "0b8e4c3a-9d2f-4a61-8e57-1c6f2a9d3b40",
        "type": "CustomerCreated",
        "aggregateId": "9a3e5c1b-7d2f-4b8a-a6e4-2c1f0d9b7e35",
        "version": 1,
        "occurredAt": "2026-12-07T15:30:00.123456Z",
        "traceId": "4bf92f3577b34da6a3ce929d0e0e4736",
        "payload": {
          "customerId": "9a3e5c1b-7d2f-4b8a-a6e4-2c1f0d9b7e35",
          "name": "Jose Lema",
          "active": true
        }
      }
      """;
  private static final String JOSE_LEMA_DEACTIVATED_WITH_UNKNOWN_FIELDS =
      """
      {
        "eventId": "1d7e9f2a-4b6c-4d8e-a0f1-3b5c7d9e2f16",
        "type": "CustomerDeactivated",
        "schemaVersion": 2,
        "aggregateId": "9a3e5c1b-7d2f-4b8a-a6e4-2c1f0d9b7e35",
        "version": 4,
        "occurredAt": "2026-12-08T09:14:47.031205Z",
        "traceId": null,
        "payload": {
          "customerId": "9a3e5c1b-7d2f-4b8a-a6e4-2c1f0d9b7e35",
          "name": "Jose Luis Lema",
          "address": "Otavalo sn y principal",
          "active": false
        }
      }
      """;
  private static final String JOSE_LEMA_EVENT_WITH_BLANK_NAME_AND_PAYLOAD_OF_MARIANELA =
      """
      {
        "eventId": "0b8e4c3a-9d2f-4a61-8e57-1c6f2a9d3b40",
        "type": "CustomerCreated",
        "aggregateId": "9a3e5c1b-7d2f-4b8a-a6e4-2c1f0d9b7e35",
        "version": 1,
        "payload": {
          "customerId": "3f6c2a8e-5b1d-4e9f-9c7a-8d2b4e6f1a05",
          "name": "   ",
          "active": true
        }
      }
      """;

  private static ValidatorFactory validatorFactory;
  private static Validator validator;

  @Mock private SynchronizeCustomerUseCase synchronizeCustomerUseCase;

  private CustomerEventsListener listener;

  @BeforeAll
  static void createValidator() {
    validatorFactory = Validation.buildDefaultValidatorFactory();
    validator = validatorFactory.getValidator();
  }

  @AfterAll
  static void closeValidatorFactory() {
    validatorFactory.close();
  }

  @BeforeEach
  void createListener() {
    listener =
        new CustomerEventsListener(
            synchronizeCustomerUseCase, JsonMapper.builder().build(), validator);
  }

  @Test
  void onCustomerEventSynchronizesRevisionOfDocumentedCustomerCreated() {
    CustomerRevision expected =
        new CustomerRevision(JOSE_LEMA_ID, CREATED_VERSION, JOSE_LEMA_NAME, true, CREATED_EVENT_ID);

    listener.onCustomerEvent(JOSE_LEMA_CREATED_EVENT);

    verify(synchronizeCustomerUseCase).synchronize(expected);
    verifyNoMoreInteractions(synchronizeCustomerUseCase);
  }

  @Test
  void onCustomerEventIgnoresFieldsOutsideTheContract() {
    CustomerRevision expected =
        new CustomerRevision(
            JOSE_LEMA_ID, DEACTIVATED_VERSION, JOSE_LUIS_LEMA_NAME, false, DEACTIVATED_EVENT_ID);

    listener.onCustomerEvent(JOSE_LEMA_DEACTIVATED_WITH_UNKNOWN_FIELDS);

    verify(synchronizeCustomerUseCase).synchronize(expected);
    verifyNoMoreInteractions(synchronizeCustomerUseCase);
  }

  @Test
  void onCustomerEventRejectsMalformedJsonWithoutSynchronizing() {
    Throwable thrown = catchThrowable(() -> listener.onCustomerEvent(MALFORMED_EVENT));

    assertThat(thrown).isInstanceOf(JacksonException.class);
    verifyNoInteractions(synchronizeCustomerUseCase);
  }

  @Test
  void onCustomerEventRejectsJsonNullAsEmptyEvent() {
    Throwable thrown = catchThrowable(() -> listener.onCustomerEvent(JSON_NULL));

    assertThat(thrown)
        .isInstanceOfSatisfying(
            ConstraintViolationException.class,
            exception -> {
              assertThat(exception).hasMessage(EMPTY_EVENT_MESSAGE);
              assertThat(exception.getConstraintViolations()).isEmpty();
            });
    verifyNoInteractions(synchronizeCustomerUseCase);
  }

  @Test
  void onCustomerEventRejectsBrokenContractListingSortedViolations() {
    Throwable thrown =
        catchThrowable(() ->
            listener.onCustomerEvent(JOSE_LEMA_EVENT_WITH_BLANK_NAME_AND_PAYLOAD_OF_MARIANELA));

    assertThat(thrown)
        .isInstanceOfSatisfying(
            ConstraintViolationException.class,
            exception -> {
              assertThat(exception.getMessage())
                  .startsWith(CONTRACT_VIOLATION_PREFIX)
                  .containsSubsequence(
                      NAME_PROPERTY, VIOLATION_DELIMITER, PAYLOAD_OF_AGGREGATE_PROPERTY);
              assertThat(exception.getConstraintViolations()).hasSize(BROKEN_RULES);
            });
    verifyNoInteractions(synchronizeCustomerUseCase);
  }
}
