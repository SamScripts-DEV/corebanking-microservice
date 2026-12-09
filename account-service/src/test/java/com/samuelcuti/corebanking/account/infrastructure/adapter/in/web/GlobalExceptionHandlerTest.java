package com.samuelcuti.corebanking.account.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.samuelcuti.corebanking.account.application.port.in.DeactivateAccountUseCase;
import com.samuelcuti.corebanking.account.application.port.in.GetAccountUseCase;
import com.samuelcuti.corebanking.account.application.port.in.ListAccountsUseCase;
import com.samuelcuti.corebanking.account.application.port.in.OpenAccountUseCase;
import com.samuelcuti.corebanking.account.application.port.in.ReplaceAccountUseCase;
import com.samuelcuti.corebanking.account.application.port.in.UpdateAccountUseCase;
import com.samuelcuti.corebanking.account.domain.exception.AccountAlreadyExistsException;
import com.samuelcuti.corebanking.account.domain.exception.AccountBusyException;
import com.samuelcuti.corebanking.account.domain.exception.AccountHasBalanceException;
import com.samuelcuti.corebanking.account.domain.exception.AccountInactiveException;
import com.samuelcuti.corebanking.account.domain.exception.AccountNotFoundException;
import com.samuelcuti.corebanking.account.domain.exception.CustomerInactiveException;
import com.samuelcuti.corebanking.account.domain.exception.CustomerNotSynchronizedException;
import com.samuelcuti.corebanking.account.domain.exception.DomainException;
import com.samuelcuti.corebanking.account.domain.exception.InitialBalanceLockedException;
import io.micrometer.tracing.Span;
import io.micrometer.tracing.TraceContext;
import io.micrometer.tracing.Tracer;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageNotWritableException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.web.context.request.async.AsyncRequestTimeoutException;

@WebMvcTest(AccountController.class)
@ExtendWith(OutputCaptureExtension.class)
class GlobalExceptionHandlerTest {

  private static final String ACCOUNTS_PATH = "/api/cuentas";
  private static final String ACCOUNT_PATH = "/api/cuentas/{accountNumber}";
  private static final String PATH_SEPARATOR = "/";

  private static final UUID JOSE_LEMA_ID = UUID.fromString("9a3e5c1b-7d2f-4b8a-a6e4-2c1f0d9b7e35");
  private static final String JOSE_LEMA_SAVINGS_NUMBER = "478758";
  private static final String MARIANELA_MONTALVO_CHECKING_NUMBER = "225487";
  private static final String JUAN_OSORIO_SAVINGS_NUMBER = "495878";
  private static final String FIVE_DIGIT_ACCOUNT_NUMBER = "47875";
  private static final String AHORRO = "Ahorro";
  private static final String PLAZO_FIJO = "Plazo fijo";
  private static final String JOSE_LEMA_INITIAL_BALANCE = "2000";
  private static final String NEGATIVE_INITIAL_BALANCE = "-1";
  private static final String THREE_DECIMALS_INITIAL_BALANCE = "2000.123";

  private static final Instant NOW = Instant.parse("2026-12-07T15:30:00Z");
  private static final String NOW_AS_JSON = "2026-12-07T15:30:00Z";
  private static final String TRACE_ID_VALUE = "4bf92f3577b34da6a3ce929d0e0e4736";

  private static final String SORT_PARAMETER = "sort";
  private static final String INTERNAL_ID = "id";

  private static final String ROOT_PATH = "$";
  private static final String ERRORS_PATH = "$.errors";
  private static final String TRACE_ID_PATH = "$.traceId";
  private static final String TYPE = "type";
  private static final String TITLE = "title";
  private static final String STATUS = "status";
  private static final String DETAIL = "detail";
  private static final String INSTANCE = "instance";
  private static final String CODE = "code";
  private static final String TIMESTAMP = "timestamp";
  private static final String TRACE_ID = "traceId";
  private static final String ERRORS = "errors";
  private static final String FIELD = "field";
  private static final String MESSAGE = "message";
  private static final String ACCOUNT_NUMBER_FIELD = "accountNumber";
  private static final String TYPE_FIELD = "type";
  private static final String INITIAL_BALANCE_FIELD = "initialBalance";
  private static final String CUSTOMER_ID_FIELD = "customerId";

  private static final String ACCOUNT_NUMBER_PATTERN_MESSAGE = "debe tener entre 6 y 10 dígitos";
  private static final String TYPE_PATTERN_MESSAGE =
      "debe ser Ahorro, Ahorros, Corriente, SAVINGS o CHECKING";
  private static final String DECIMAL_MIN_MESSAGE = "debe ser mayor o igual a 0.00";
  private static final String DIGITS_MESSAGE =
      "debe tener como máximo 13 dígitos enteros y 2 decimales";
  private static final String NOT_NULL_MESSAGE = "es obligatorio";
  private static final String UNSUPPORTED_SORT_MESSAGE =
      "solo se puede ordenar por accountNumber, type, customerId";
  private static final String UNREADABLE_BODY_DETAIL =
      "El cuerpo de la solicitud no es un JSON válido o contiene valores no permitidos";

  private static final String ERROR_TYPE_BASE = "https://api.corebanking.local/errors/";
  private static final String VALIDATION_ERROR = "VALIDATION_ERROR";
  private static final String VALIDATION_ERROR_TYPE = ERROR_TYPE_BASE + "validation-error";
  private static final String VALIDATION_ERROR_DETAIL = "La solicitud contiene datos inválidos";
  private static final String METHOD_NOT_ALLOWED_TYPE = ERROR_TYPE_BASE + "method-not-allowed";
  private static final String INTERNAL_ERROR = "INTERNAL_ERROR";
  private static final String INTERNAL_ERROR_TYPE = ERROR_TYPE_BASE + "internal-error";
  private static final String INTERNAL_ERROR_DETAIL =
      "Ocurrió un error inesperado. Intente nuevamente más tarde";
  private static final String UNEXPECTED_FAILURE_CAUSE = "connection to account_db refused";
  private static final String UNWRITABLE_RESPONSE_CAUSE = "could not write AccountResponse";
  private static final String UNEXPECTED_ERROR_LOG = "Unexpected error while handling the request";
  private static final String INFO_LEVEL = "INFO";
  private static final String ACCOUNT_HAS_BALANCE_REJECTION_LOG =
      "Request rejected by domain rule ACCOUNT_HAS_BALANCE with HTTP status 422";

  private static final String OPENING_JSON_TEMPLATE =
      """
      {
        "accountNumber": "%s",
        "type": "%s",
        "initialBalance": %s,
        "customerId": "%s"
      }
      """;
  private static final String EMPTY_OPENING_JSON = "{}";
  private static final String REPLACEMENT_JSON =
      """
      {"type": "Corriente", "initialBalance": 1000}
      """;
  private static final String CORRIENTE_PATCH_JSON =
      """
      {"type": "Corriente"}
      """;
  private static final String TRUNCATED_PATCH_JSON =
      """
      {"type": "Corriente"
      """;
  private static final String ACCOUNT_NUMBER_PATCH_JSON =
      """
      {"accountNumber": "225487"}
      """;

  private final MockMvcTester mvc;

  @MockitoBean private OpenAccountUseCase openAccountUseCase;
  @MockitoBean private GetAccountUseCase getAccountUseCase;
  @MockitoBean private ListAccountsUseCase listAccountsUseCase;
  @MockitoBean private ReplaceAccountUseCase replaceAccountUseCase;
  @MockitoBean private UpdateAccountUseCase updateAccountUseCase;
  @MockitoBean private DeactivateAccountUseCase deactivateAccountUseCase;
  @MockitoBean private Clock clock;
  @MockitoBean private Tracer tracer;

  @Autowired
  GlobalExceptionHandlerTest(MockMvcTester mvc) {
    this.mvc = mvc;
  }

  @BeforeEach
  void fixClockAndCurrentTrace() {
    when(clock.instant()).thenReturn(NOW);
    Span currentSpan = mock(Span.class);
    TraceContext traceContext = mock(TraceContext.class);
    when(traceContext.traceId()).thenReturn(TRACE_ID_VALUE);
    when(currentSpan.context()).thenReturn(traceContext);
    when(tracer.currentSpan()).thenReturn(currentSpan);
  }

  @ParameterizedTest
  @MethodSource("domainFailures")
  void domainExceptionBecomesProblemDetailWithItsStatusCodeAndSpanishDetail(
      AccountOperation operation,
      String accountNumber,
      DomainException failure,
      HttpStatus status,
      String code,
      String slug,
      String detail) {
    givenOperationFails(operation, accountNumber, failure);

    MvcTestResult result = perform(operation, accountNumber);

    assertThat(result)
        .hasStatus(status)
        .hasContentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)
        .bodyJson()
        .extractingPath(ROOT_PATH)
        .asMap()
        .containsEntry(TYPE, ERROR_TYPE_BASE + slug)
        .containsEntry(TITLE, status.getReasonPhrase())
        .containsEntry(STATUS, status.value())
        .containsEntry(DETAIL, detail)
        .containsEntry(INSTANCE, expectedInstance(operation, accountNumber))
        .containsEntry(CODE, code)
        .containsEntry(TIMESTAMP, NOW_AS_JSON)
        .containsEntry(TRACE_ID, TRACE_ID_VALUE);
  }

  @ParameterizedTest
  @MethodSource("openingsWithOneInvalidField")
  void invalidFieldIsReportedByNameWithSpanishMessage(
      String opening, String field, String message) {
    MvcTestResult result = postOpening(opening);

    assertThat(result)
        .hasStatus(HttpStatus.BAD_REQUEST)
        .bodyJson()
        .extractingPath(ROOT_PATH)
        .asMap()
        .containsEntry(TYPE, VALIDATION_ERROR_TYPE)
        .containsEntry(DETAIL, VALIDATION_ERROR_DETAIL)
        .containsEntry(CODE, VALIDATION_ERROR)
        .containsEntry(TIMESTAMP, NOW_AS_JSON)
        .containsEntry(TRACE_ID, TRACE_ID_VALUE)
        .containsEntry(ERRORS, List.of(invalidField(field, message)));
  }

  @Test
  void everyMissingFieldIsReportedAsMandatory() {
    MvcTestResult result = postOpening(EMPTY_OPENING_JSON);

    assertThat(result)
        .hasStatus(HttpStatus.BAD_REQUEST)
        .bodyJson()
        .extractingPath(ERRORS_PATH)
        .asArray()
        .containsExactlyInAnyOrder(
            invalidField(ACCOUNT_NUMBER_FIELD, NOT_NULL_MESSAGE),
            invalidField(TYPE_FIELD, NOT_NULL_MESSAGE),
            invalidField(INITIAL_BALANCE_FIELD, NOT_NULL_MESSAGE),
            invalidField(CUSTOMER_ID_FIELD, NOT_NULL_MESSAGE));
    verifyNoInteractions(openAccountUseCase);
  }

  @Test
  void sortByInternalIdIsRejectedListingSupportedProperties() {
    MvcTestResult result =
        mvc.get().uri(ACCOUNTS_PATH).param(SORT_PARAMETER, INTERNAL_ID).exchange();

    assertThat(result)
        .hasStatus(HttpStatus.BAD_REQUEST)
        .bodyJson()
        .extractingPath(ROOT_PATH)
        .asMap()
        .containsEntry(TYPE, VALIDATION_ERROR_TYPE)
        .containsEntry(DETAIL, VALIDATION_ERROR_DETAIL)
        .containsEntry(CODE, VALIDATION_ERROR)
        .containsEntry(TIMESTAMP, NOW_AS_JSON)
        .containsEntry(TRACE_ID, TRACE_ID_VALUE)
        .containsEntry(ERRORS, List.of(invalidField(SORT_PARAMETER, UNSUPPORTED_SORT_MESSAGE)));
    verifyNoInteractions(listAccountsUseCase);
  }

  @ParameterizedTest
  @ValueSource(strings = {TRUNCATED_PATCH_JSON, ACCOUNT_NUMBER_PATCH_JSON})
  void unreadableBodyBecomesValidationErrorWithoutCallingUseCase(String body) {
    MvcTestResult result = patch(JOSE_LEMA_SAVINGS_NUMBER, body);

    assertThat(result)
        .hasStatus(HttpStatus.BAD_REQUEST)
        .bodyJson()
        .extractingPath(ROOT_PATH)
        .asMap()
        .containsEntry(TYPE, VALIDATION_ERROR_TYPE)
        .containsEntry(DETAIL, UNREADABLE_BODY_DETAIL)
        .containsEntry(CODE, VALIDATION_ERROR)
        .containsEntry(TIMESTAMP, NOW_AS_JSON)
        .containsEntry(TRACE_ID, TRACE_ID_VALUE);
    verifyNoInteractions(updateAccountUseCase);
  }

  @Test
  void unsupportedMethodGetsCodeFromHttpStatus() {
    MvcTestResult result = mvc.patch().uri(ACCOUNTS_PATH).exchange();

    assertThat(result)
        .hasStatus(HttpStatus.METHOD_NOT_ALLOWED)
        .bodyJson()
        .extractingPath(ROOT_PATH)
        .asMap()
        .containsEntry(TYPE, METHOD_NOT_ALLOWED_TYPE)
        .containsEntry(CODE, HttpStatus.METHOD_NOT_ALLOWED.name())
        .containsEntry(TIMESTAMP, NOW_AS_JSON)
        .containsEntry(TRACE_ID, TRACE_ID_VALUE);
  }

  @Test
  void unexpectedFailureBecomesInternalErrorWithoutLeakingItsCause() {
    when(getAccountUseCase.get(JOSE_LEMA_SAVINGS_NUMBER))
        .thenThrow(new IllegalStateException(UNEXPECTED_FAILURE_CAUSE));

    MvcTestResult result = mvc.get().uri(ACCOUNT_PATH, JOSE_LEMA_SAVINGS_NUMBER).exchange();

    assertThat(result)
        .hasStatus(HttpStatus.INTERNAL_SERVER_ERROR)
        .bodyJson()
        .extractingPath(ROOT_PATH)
        .asMap()
        .containsOnlyKeys(TYPE, TITLE, STATUS, DETAIL, INSTANCE, CODE, TIMESTAMP, TRACE_ID)
        .containsEntry(TYPE, INTERNAL_ERROR_TYPE)
        .containsEntry(DETAIL, INTERNAL_ERROR_DETAIL)
        .containsEntry(CODE, INTERNAL_ERROR)
        .containsEntry(TIMESTAMP, NOW_AS_JSON)
        .containsEntry(TRACE_ID, TRACE_ID_VALUE);
  }

  @ParameterizedTest
  @MethodSource("frameworkServerFailures")
  void frameworkServerFailureBecomesInternalErrorAndLogsItsCause(
      RuntimeException failure, HttpStatus status, CapturedOutput output) {
    when(getAccountUseCase.get(JOSE_LEMA_SAVINGS_NUMBER)).thenThrow(failure);

    MvcTestResult result = mvc.get().uri(ACCOUNT_PATH, JOSE_LEMA_SAVINGS_NUMBER).exchange();

    assertThat(result)
        .hasStatus(status)
        .bodyJson()
        .extractingPath(ROOT_PATH)
        .asMap()
        .containsOnlyKeys(TYPE, TITLE, STATUS, DETAIL, INSTANCE, CODE, TIMESTAMP, TRACE_ID)
        .containsEntry(TYPE, INTERNAL_ERROR_TYPE)
        .containsEntry(DETAIL, INTERNAL_ERROR_DETAIL)
        .containsEntry(CODE, INTERNAL_ERROR);
    assertThat(output.getOut()).contains(UNEXPECTED_ERROR_LOG, failure.getClass().getName());
  }

  @Test
  void domainRejectionIsLoggedAtInfoWithCodeAndStatusButWithoutAccountNumber(
      CapturedOutput output) {
    doThrow(new AccountHasBalanceException(JOSE_LEMA_SAVINGS_NUMBER))
        .when(deactivateAccountUseCase)
        .deactivate(JOSE_LEMA_SAVINGS_NUMBER);

    MvcTestResult result = mvc.delete().uri(ACCOUNT_PATH, JOSE_LEMA_SAVINGS_NUMBER).exchange();

    assertThat(result).hasStatus(HttpStatus.UNPROCESSABLE_CONTENT);
    assertThat(output.getOut().lines())
        .anySatisfy(
            line -> assertThat(line).contains(INFO_LEVEL, ACCOUNT_HAS_BALANCE_REJECTION_LOG));
    assertThat(output.getOut()).doesNotContain(JOSE_LEMA_SAVINGS_NUMBER);
  }

  @Test
  void traceIdIsOmittedWithoutCurrentSpan() {
    when(tracer.currentSpan()).thenReturn(null);
    when(getAccountUseCase.get(JOSE_LEMA_SAVINGS_NUMBER))
        .thenThrow(new AccountNotFoundException(JOSE_LEMA_SAVINGS_NUMBER));

    MvcTestResult result = mvc.get().uri(ACCOUNT_PATH, JOSE_LEMA_SAVINGS_NUMBER).exchange();

    assertThat(result).hasStatus(HttpStatus.NOT_FOUND).bodyJson().doesNotHavePath(TRACE_ID_PATH);
  }

  private void givenOperationFails(
      AccountOperation operation, String accountNumber, DomainException failure) {
    switch (operation) {
      case OPEN -> when(openAccountUseCase.open(any())).thenThrow(failure);
      case GET -> when(getAccountUseCase.get(accountNumber)).thenThrow(failure);
      case REPLACE -> when(replaceAccountUseCase.replace(any())).thenThrow(failure);
      case UPDATE -> when(updateAccountUseCase.update(any())).thenThrow(failure);
      case DEACTIVATE -> doThrow(failure).when(deactivateAccountUseCase).deactivate(accountNumber);
    }
  }

  private MvcTestResult perform(AccountOperation operation, String accountNumber) {
    return switch (operation) {
      case OPEN -> postOpening(openingJson(accountNumber, AHORRO, JOSE_LEMA_INITIAL_BALANCE));
      case GET -> mvc.get().uri(ACCOUNT_PATH, accountNumber).exchange();
      case REPLACE ->
          mvc.put()
              .uri(ACCOUNT_PATH, accountNumber)
              .contentType(MediaType.APPLICATION_JSON)
              .content(REPLACEMENT_JSON)
              .exchange();
      case UPDATE -> patch(accountNumber, CORRIENTE_PATCH_JSON);
      case DEACTIVATE -> mvc.delete().uri(ACCOUNT_PATH, accountNumber).exchange();
    };
  }

  private MvcTestResult postOpening(String opening) {
    return mvc.post()
        .uri(ACCOUNTS_PATH)
        .contentType(MediaType.APPLICATION_JSON)
        .content(opening)
        .exchange();
  }

  private MvcTestResult patch(String accountNumber, String body) {
    return mvc.patch()
        .uri(ACCOUNT_PATH, accountNumber)
        .contentType(MediaType.APPLICATION_JSON)
        .content(body)
        .exchange();
  }

  private static String expectedInstance(AccountOperation operation, String accountNumber) {
    if (operation == AccountOperation.OPEN) {
      return ACCOUNTS_PATH;
    }
    return ACCOUNTS_PATH + PATH_SEPARATOR + accountNumber;
  }

  private static String openingJson(String accountNumber, String type, String initialBalance) {
    return OPENING_JSON_TEMPLATE.formatted(accountNumber, type, initialBalance, JOSE_LEMA_ID);
  }

  private static Map<String, String> invalidField(String field, String message) {
    return Map.of(FIELD, field, MESSAGE, message);
  }

  private static Stream<Arguments> openingsWithOneInvalidField() {
    return Stream.of(
        Arguments.of(
            openingJson(FIVE_DIGIT_ACCOUNT_NUMBER, AHORRO, JOSE_LEMA_INITIAL_BALANCE),
            ACCOUNT_NUMBER_FIELD,
            ACCOUNT_NUMBER_PATTERN_MESSAGE),
        Arguments.of(
            openingJson(JOSE_LEMA_SAVINGS_NUMBER, PLAZO_FIJO, JOSE_LEMA_INITIAL_BALANCE),
            TYPE_FIELD,
            TYPE_PATTERN_MESSAGE),
        Arguments.of(
            openingJson(JOSE_LEMA_SAVINGS_NUMBER, AHORRO, NEGATIVE_INITIAL_BALANCE),
            INITIAL_BALANCE_FIELD,
            DECIMAL_MIN_MESSAGE),
        Arguments.of(
            openingJson(JOSE_LEMA_SAVINGS_NUMBER, AHORRO, THREE_DECIMALS_INITIAL_BALANCE),
            INITIAL_BALANCE_FIELD,
            DIGITS_MESSAGE));
  }

  private static Stream<Arguments> frameworkServerFailures() {
    return Stream.of(
        Arguments.of(
            new HttpMessageNotWritableException(UNWRITABLE_RESPONSE_CAUSE),
            HttpStatus.INTERNAL_SERVER_ERROR),
        Arguments.of(new AsyncRequestTimeoutException(), HttpStatus.SERVICE_UNAVAILABLE));
  }

  private static Stream<Arguments> domainFailures() {
    return Stream.of(
        Arguments.of(
            AccountOperation.GET,
            MARIANELA_MONTALVO_CHECKING_NUMBER,
            new AccountNotFoundException(MARIANELA_MONTALVO_CHECKING_NUMBER),
            HttpStatus.NOT_FOUND,
            "ACCOUNT_NOT_FOUND",
            "account-not-found",
            "No existe la cuenta " + MARIANELA_MONTALVO_CHECKING_NUMBER),
        Arguments.of(
            AccountOperation.OPEN,
            JOSE_LEMA_SAVINGS_NUMBER,
            new AccountAlreadyExistsException(JOSE_LEMA_SAVINGS_NUMBER),
            HttpStatus.CONFLICT,
            "ACCOUNT_ALREADY_EXISTS",
            "account-already-exists",
            "Ya existe una cuenta con el número " + JOSE_LEMA_SAVINGS_NUMBER),
        Arguments.of(
            AccountOperation.REPLACE,
            JOSE_LEMA_SAVINGS_NUMBER,
            new AccountBusyException(),
            HttpStatus.CONFLICT,
            "ACCOUNT_BUSY",
            "account-busy",
            "La cuenta está procesando otra operación. Intente nuevamente"),
        Arguments.of(
            AccountOperation.UPDATE,
            JUAN_OSORIO_SAVINGS_NUMBER,
            new AccountInactiveException(JUAN_OSORIO_SAVINGS_NUMBER),
            HttpStatus.UNPROCESSABLE_CONTENT,
            "ACCOUNT_INACTIVE",
            "account-inactive",
            "La cuenta " + JUAN_OSORIO_SAVINGS_NUMBER + " se encuentra inactiva"),
        Arguments.of(
            AccountOperation.DEACTIVATE,
            JOSE_LEMA_SAVINGS_NUMBER,
            new AccountHasBalanceException(JOSE_LEMA_SAVINGS_NUMBER),
            HttpStatus.UNPROCESSABLE_CONTENT,
            "ACCOUNT_HAS_BALANCE",
            "account-has-balance",
            "La cuenta " + JOSE_LEMA_SAVINGS_NUMBER + " tiene saldo y no puede desactivarse"),
        Arguments.of(
            AccountOperation.OPEN,
            JOSE_LEMA_SAVINGS_NUMBER,
            new CustomerInactiveException(JOSE_LEMA_ID),
            HttpStatus.UNPROCESSABLE_CONTENT,
            "CUSTOMER_INACTIVE",
            "customer-inactive",
            "El cliente " + JOSE_LEMA_ID + " se encuentra inactivo"),
        Arguments.of(
            AccountOperation.OPEN,
            JOSE_LEMA_SAVINGS_NUMBER,
            new CustomerNotSynchronizedException(JOSE_LEMA_ID),
            HttpStatus.UNPROCESSABLE_CONTENT,
            "CUSTOMER_NOT_SYNCHRONIZED",
            "customer-not-synchronized",
            "El cliente "
                + JOSE_LEMA_ID
                + " aún no está disponible para operar cuentas. Intente nuevamente en unos segundos"),
        Arguments.of(
            AccountOperation.REPLACE,
            JOSE_LEMA_SAVINGS_NUMBER,
            new InitialBalanceLockedException(JOSE_LEMA_SAVINGS_NUMBER),
            HttpStatus.UNPROCESSABLE_CONTENT,
            "INITIAL_BALANCE_LOCKED",
            "initial-balance-locked",
            "El saldo inicial de la cuenta "
                + JOSE_LEMA_SAVINGS_NUMBER
                + " no puede modificarse porque ya tiene movimientos"),
        Arguments.of(
            AccountOperation.UPDATE,
            MARIANELA_MONTALVO_CHECKING_NUMBER,
            new InitialBalanceLockedException(MARIANELA_MONTALVO_CHECKING_NUMBER),
            HttpStatus.UNPROCESSABLE_CONTENT,
            "INITIAL_BALANCE_LOCKED",
            "initial-balance-locked",
            "El saldo inicial de la cuenta "
                + MARIANELA_MONTALVO_CHECKING_NUMBER
                + " no puede modificarse porque ya tiene movimientos"));
  }

  private enum AccountOperation {
    OPEN,
    GET,
    REPLACE,
    UPDATE,
    DEACTIVATE
  }
}
