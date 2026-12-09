package com.samuelcuti.corebanking.account.infrastructure.adapter.in.messaging;

import static com.samuelcuti.corebanking.account.infrastructure.adapter.in.messaging.CustomerEventsListener.TRACE_ID_MDC_KEY;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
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
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.MDC;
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
  private static final String JOSE_LEMA_TRACE_ID = "4bf92f3577b34da6a3ce929d0e0e4736";
  private static final String UPPERCASE_TRACE_ID = "4BF92F3577B34DA6A3CE929D0E0E4736";
  private static final String SHORT_TRACE_ID = "4bf92f3577b34da6";
  private static final String TRACE_ID_WITH_FORGED_LOG_LINE =
      "4bf92f3577b34da6a3ce929d0e0e4736\nINFO forged";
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

    listener.onCustomerEvent(JOSE_LEMA_CREATED_EVENT, null);

    verify(synchronizeCustomerUseCase).synchronize(expected);
    verifyNoMoreInteractions(synchronizeCustomerUseCase);
  }

  @Test
  void onCustomerEventKeepsTraceIdOfHeaderInLogContextOnlyWhileSynchronizing() {
    AtomicReference<String> traceIdWhileSynchronizing = traceIdSeenWhileSynchronizing();

    listener.onCustomerEvent(JOSE_LEMA_CREATED_EVENT, JOSE_LEMA_TRACE_ID.getBytes(UTF_8));

    assertThat(traceIdWhileSynchronizing).hasValue(JOSE_LEMA_TRACE_ID);
    assertThat(MDC.get(TRACE_ID_MDC_KEY)).isNull();
  }

  @ParameterizedTest
  @ValueSource(strings = {UPPERCASE_TRACE_ID, SHORT_TRACE_ID, TRACE_ID_WITH_FORGED_LOG_LINE})
  void onCustomerEventIgnoresTraceIdHeaderOutsideW3cFormat(String traceIdHeader) {
    AtomicReference<String> traceIdWhileSynchronizing = traceIdSeenWhileSynchronizing();

    listener.onCustomerEvent(JOSE_LEMA_CREATED_EVENT, traceIdHeader.getBytes(UTF_8));

    assertThat(traceIdWhileSynchronizing).hasNullValue();
    verify(synchronizeCustomerUseCase).synchronize(any());
  }

  @Test
  void onCustomerEventClearsTraceIdOfHeaderWhenEventIsRejected() {
    Throwable thrown =
        catchThrowable(
            () -> listener.onCustomerEvent(MALFORMED_EVENT, JOSE_LEMA_TRACE_ID.getBytes(UTF_8)));

    assertThat(thrown).isInstanceOf(JacksonException.class);
    assertThat(MDC.get(TRACE_ID_MDC_KEY)).isNull();
  }

  private AtomicReference<String> traceIdSeenWhileSynchronizing() {
    AtomicReference<String> traceIdWhileSynchronizing = new AtomicReference<>();
    doAnswer(
            invocation -> {
              traceIdWhileSynchronizing.set(MDC.get(TRACE_ID_MDC_KEY));
              return null;
            })
        .when(synchronizeCustomerUseCase)
        .synchronize(any());
    return traceIdWhileSynchronizing;
  }

  @Test
  void onCustomerEventIgnoresFieldsOutsideTheContract() {
    CustomerRevision expected =
        new CustomerRevision(
            JOSE_LEMA_ID, DEACTIVATED_VERSION, JOSE_LUIS_LEMA_NAME, false, DEACTIVATED_EVENT_ID);

    listener.onCustomerEvent(JOSE_LEMA_DEACTIVATED_WITH_UNKNOWN_FIELDS, null);

    verify(synchronizeCustomerUseCase).synchronize(expected);
    verifyNoMoreInteractions(synchronizeCustomerUseCase);
  }

  @Test
  void onCustomerEventRejectsMalformedJsonWithoutSynchronizing() {
    Throwable thrown = catchThrowable(() -> listener.onCustomerEvent(MALFORMED_EVENT, null));

    assertThat(thrown).isInstanceOf(JacksonException.class);
    verifyNoInteractions(synchronizeCustomerUseCase);
  }

  @Test
  void onCustomerEventRejectsJsonNullAsEmptyEvent() {
    Throwable thrown = catchThrowable(() -> listener.onCustomerEvent(JSON_NULL, null));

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
            listener.onCustomerEvent(
                JOSE_LEMA_EVENT_WITH_BLANK_NAME_AND_PAYLOAD_OF_MARIANELA, null));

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
