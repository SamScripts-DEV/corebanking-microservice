package com.samuelcuti.corebanking.customer.infrastructure.adapter.in.web;

import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.JOSE_LEMA_IDENTIFICATION;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.samuelcuti.corebanking.customer.application.port.in.DeactivateCustomerUseCase;
import com.samuelcuti.corebanking.customer.application.port.in.GetCustomerUseCase;
import com.samuelcuti.corebanking.customer.application.port.in.ListCustomersUseCase;
import com.samuelcuti.corebanking.customer.application.port.in.RegisterCustomerUseCase;
import com.samuelcuti.corebanking.customer.application.port.in.ReplaceCustomerUseCase;
import com.samuelcuti.corebanking.customer.application.port.in.UpdateCustomerUseCase;
import com.samuelcuti.corebanking.customer.domain.exception.ConcurrentCustomerUpdateException;
import com.samuelcuti.corebanking.customer.domain.exception.CustomerInactiveException;
import com.samuelcuti.corebanking.customer.domain.exception.CustomerNotFoundException;
import com.samuelcuti.corebanking.customer.domain.exception.DomainException;
import com.samuelcuti.corebanking.customer.domain.exception.IdentificationAlreadyExistsException;
import com.samuelcuti.corebanking.customer.domain.exception.InvalidAgeException;
import com.samuelcuti.corebanking.customer.domain.exception.InvalidIdentificationException;
import com.samuelcuti.corebanking.customer.domain.model.Identification;
import io.micrometer.tracing.Span;
import io.micrometer.tracing.TraceContext;
import io.micrometer.tracing.Tracer;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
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

@WebMvcTest(CustomerController.class)
@ExtendWith(OutputCaptureExtension.class)
class GlobalExceptionHandlerTest {

  private static final String CUSTOMERS_PATH = "/api/clientes";
  private static final String CUSTOMER_PATH = "/api/clientes/{customerId}";
  private static final UUID JOSE_LEMA_CUSTOMER_ID =
      UUID.fromString("8d3f6b2a-5c7e-4f19-a0b4-6e2d9c7f1a35");
  private static final String MALFORMED_CUSTOMER_ID = "478758";
  private static final String INVALID_IDENTIFICATION = "1002456787";
  private static final int UNDERAGE = 17;
  private static final Instant NOW = Instant.parse("2026-12-07T15:30:00Z");
  private static final String NOW_AS_JSON = "2026-12-07T15:30:00Z";
  private static final String TRACE_ID_VALUE = "4bf92f3577b34da6a3ce929d0e0e4736";

  private static final String SORT_PARAMETER = "sort";
  private static final String UNSUPPORTED_SORT = "passwordHash";
  private static final String ASCII_CHARACTER = "a";
  private static final int PASSWORD_MAX_BYTES = 72;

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
  private static final String FIELD = "field";
  private static final String MESSAGE = "message";
  private static final String PATH_SEPARATOR = "/";
  private static final String NAME_FIELD = "name";
  private static final String PASSWORD_FIELD = "password";
  private static final String NOT_BLANK_MESSAGE = "no debe estar vacío";
  private static final String MIN_PASSWORD_LENGTH_MESSAGE = "debe tener al menos 4 caracteres";
  private static final String MAX_PASSWORD_BYTES_MESSAGE = "no debe superar 72 bytes";
  private static final String UNSUPPORTED_SORT_MESSAGE =
      "solo se puede ordenar por name, identification, age";
  private static final String MALFORMED_CUSTOMER_ID_DETAIL =
      "El parámetro customerId no tiene un formato válido";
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
  private static final String UNEXPECTED_FAILURE_CAUSE = "connection to customer_db refused";
  private static final String UNWRITABLE_RESPONSE_CAUSE = "could not write CustomerResponse";
  private static final String UNEXPECTED_ERROR_LOG = "Unexpected error while handling the request";
  private static final String INFO_LEVEL = "INFO";
  private static final String IDENTIFICATION_ALREADY_EXISTS_REJECTION_LOG =
      "Request rejected by domain rule IDENTIFICATION_ALREADY_EXISTS with HTTP status 409";

  private static final String REQUEST_WITHOUT_NAME_JSON =
      """
      {
        "gender": "MALE",
        "age": 35,
        "identification": "1002456786",
        "address": "Otavalo sn y principal",
        "phone": "098254785",
        "password": "1234"
      }
      """;
  private static final String SHORT_PASSWORD = "123";
  private static final String PASSWORD_PATCH_JSON_TEMPLATE =
      """
      {"password": "%s"}
      """;
  private static final String UNKNOWN_GENDER_PATCH_JSON =
      """
      {"gender": "UNKNOWN"}
      """;

  private final MockMvcTester mvc;

  @MockitoBean private RegisterCustomerUseCase registerCustomerUseCase;
  @MockitoBean private GetCustomerUseCase getCustomerUseCase;
  @MockitoBean private ListCustomersUseCase listCustomersUseCase;
  @MockitoBean private ReplaceCustomerUseCase replaceCustomerUseCase;
  @MockitoBean private UpdateCustomerUseCase updateCustomerUseCase;
  @MockitoBean private DeactivateCustomerUseCase deactivateCustomerUseCase;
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
      DomainException failure, HttpStatus status, String code, String slug, String detail) {
    when(getCustomerUseCase.get(JOSE_LEMA_CUSTOMER_ID)).thenThrow(failure);

    MvcTestResult result = mvc.get().uri(CUSTOMER_PATH, JOSE_LEMA_CUSTOMER_ID).exchange();

    assertThat(result)
        .hasStatus(status)
        .hasContentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON);
    assertThat(result)
        .bodyJson()
        .extractingPath(ROOT_PATH)
        .asMap()
        .containsEntry(TYPE, ERROR_TYPE_BASE + slug)
        .containsEntry(TITLE, status.getReasonPhrase())
        .containsEntry(STATUS, status.value())
        .containsEntry(DETAIL, detail)
        .containsEntry(INSTANCE, CUSTOMERS_PATH + PATH_SEPARATOR + JOSE_LEMA_CUSTOMER_ID)
        .containsEntry(CODE, code)
        .containsEntry(TIMESTAMP, NOW_AS_JSON)
        .containsEntry(TRACE_ID, TRACE_ID_VALUE);
  }

  @Test
  void missingFieldIsReportedByNameWithSpanishMessage() {
    MvcTestResult result =
        mvc.post()
            .uri(CUSTOMERS_PATH)
            .contentType(MediaType.APPLICATION_JSON)
            .content(REQUEST_WITHOUT_NAME_JSON)
            .exchange();

    assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
    assertThat(result)
        .bodyJson()
        .extractingPath(ROOT_PATH)
        .asMap()
        .containsEntry(TYPE, VALIDATION_ERROR_TYPE)
        .containsEntry(DETAIL, VALIDATION_ERROR_DETAIL)
        .containsEntry(CODE, VALIDATION_ERROR)
        .containsEntry(TIMESTAMP, NOW_AS_JSON)
        .containsEntry(TRACE_ID, TRACE_ID_VALUE);
    assertThat(result)
        .bodyJson()
        .extractingPath(ERRORS_PATH)
        .asArray()
        .containsExactly(invalidField(NAME_FIELD, NOT_BLANK_MESSAGE));
    verifyNoInteractions(registerCustomerUseCase);
  }

  @Test
  void tooShortPasswordIsReportedWithoutEchoingIt() {
    MvcTestResult result = patchPassword(SHORT_PASSWORD);

    assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
    assertThat(result)
        .bodyJson()
        .extractingPath(ERRORS_PATH)
        .asArray()
        .containsExactly(invalidField(PASSWORD_FIELD, MIN_PASSWORD_LENGTH_MESSAGE));
    assertThat(result).bodyText().doesNotContain(SHORT_PASSWORD);
    verifyNoInteractions(updateCustomerUseCase);
  }

  @Test
  void passwordOverBcryptLimitIsReportedInBytes() {
    MvcTestResult result = patchPassword(ASCII_CHARACTER.repeat(PASSWORD_MAX_BYTES + 1));

    assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
    assertThat(result)
        .bodyJson()
        .extractingPath(ERRORS_PATH)
        .asArray()
        .containsExactly(invalidField(PASSWORD_FIELD, MAX_PASSWORD_BYTES_MESSAGE));
  }

  @Test
  void unsupportedSortPropertyIsReportedOnSortFieldWithoutEchoingIt() {
    MvcTestResult result =
        mvc.get().uri(CUSTOMERS_PATH).param(SORT_PARAMETER, UNSUPPORTED_SORT).exchange();

    assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
    assertThat(result)
        .bodyJson()
        .extractingPath(ROOT_PATH)
        .asMap()
        .containsEntry(TYPE, VALIDATION_ERROR_TYPE)
        .containsEntry(CODE, VALIDATION_ERROR)
        .containsEntry(TRACE_ID, TRACE_ID_VALUE);
    assertThat(result)
        .bodyJson()
        .extractingPath(ERRORS_PATH)
        .asArray()
        .containsExactly(invalidField(SORT_PARAMETER, UNSUPPORTED_SORT_MESSAGE));
    assertThat(result).bodyText().doesNotContain(UNSUPPORTED_SORT);
    verifyNoInteractions(listCustomersUseCase);
  }

  @Test
  void malformedCustomerIdDetailNamesOnlyTheParameter() {
    MvcTestResult result = mvc.get().uri(CUSTOMER_PATH, MALFORMED_CUSTOMER_ID).exchange();

    assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
    assertThat(result)
        .bodyJson()
        .extractingPath(ROOT_PATH)
        .asMap()
        .containsEntry(TYPE, VALIDATION_ERROR_TYPE)
        .containsEntry(DETAIL, MALFORMED_CUSTOMER_ID_DETAIL)
        .containsEntry(INSTANCE, CUSTOMERS_PATH + PATH_SEPARATOR + MALFORMED_CUSTOMER_ID)
        .containsEntry(CODE, VALIDATION_ERROR)
        .containsEntry(TIMESTAMP, NOW_AS_JSON)
        .containsEntry(TRACE_ID, TRACE_ID_VALUE);
  }

  @Test
  void unreadableBodyBecomesValidationError() {
    MvcTestResult result =
        mvc.patch()
            .uri(CUSTOMER_PATH, JOSE_LEMA_CUSTOMER_ID)
            .contentType(MediaType.APPLICATION_JSON)
            .content(UNKNOWN_GENDER_PATCH_JSON)
            .exchange();

    assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
    assertThat(result)
        .bodyJson()
        .extractingPath(ROOT_PATH)
        .asMap()
        .containsEntry(TYPE, VALIDATION_ERROR_TYPE)
        .containsEntry(DETAIL, UNREADABLE_BODY_DETAIL)
        .containsEntry(CODE, VALIDATION_ERROR);
    verifyNoInteractions(updateCustomerUseCase);
  }

  @Test
  void unsupportedMethodGetsCodeFromHttpStatus() {
    MvcTestResult result = mvc.patch().uri(CUSTOMERS_PATH).exchange();

    assertThat(result).hasStatus(HttpStatus.METHOD_NOT_ALLOWED);
    assertThat(result)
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
    when(getCustomerUseCase.get(JOSE_LEMA_CUSTOMER_ID))
        .thenThrow(new IllegalStateException(UNEXPECTED_FAILURE_CAUSE));

    MvcTestResult result = mvc.get().uri(CUSTOMER_PATH, JOSE_LEMA_CUSTOMER_ID).exchange();

    assertThat(result)
        .hasStatus(HttpStatus.INTERNAL_SERVER_ERROR)
        .bodyText()
        .doesNotContain(UNEXPECTED_FAILURE_CAUSE);
    assertThat(result)
        .bodyJson()
        .extractingPath(ROOT_PATH)
        .asMap()
        .containsEntry(TYPE, INTERNAL_ERROR_TYPE)
        .containsEntry(DETAIL, INTERNAL_ERROR_DETAIL)
        .containsEntry(CODE, INTERNAL_ERROR)
        .containsEntry(TRACE_ID, TRACE_ID_VALUE);
  }

  @ParameterizedTest
  @MethodSource("frameworkServerFailures")
  void frameworkServerFailureBecomesInternalErrorAndLogsItsCause(
      RuntimeException failure, HttpStatus status, CapturedOutput output) {
    when(getCustomerUseCase.get(JOSE_LEMA_CUSTOMER_ID)).thenThrow(failure);

    MvcTestResult result = mvc.get().uri(CUSTOMER_PATH, JOSE_LEMA_CUSTOMER_ID).exchange();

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

  private static Stream<Arguments> frameworkServerFailures() {
    return Stream.of(
        Arguments.of(
            new HttpMessageNotWritableException(UNWRITABLE_RESPONSE_CAUSE),
            HttpStatus.INTERNAL_SERVER_ERROR),
        Arguments.of(new AsyncRequestTimeoutException(), HttpStatus.SERVICE_UNAVAILABLE));
  }

  @Test
  void domainRejectionIsLoggedAtInfoWithCodeAndStatusButWithoutIdentification(
      CapturedOutput output) {
    when(getCustomerUseCase.get(JOSE_LEMA_CUSTOMER_ID))
        .thenThrow(
            new IdentificationAlreadyExistsException(new Identification(JOSE_LEMA_IDENTIFICATION)));

    MvcTestResult result = mvc.get().uri(CUSTOMER_PATH, JOSE_LEMA_CUSTOMER_ID).exchange();

    assertThat(result).hasStatus(HttpStatus.CONFLICT);
    assertThat(output.getOut().lines())
        .anySatisfy(line ->
            assertThat(line).contains(INFO_LEVEL, IDENTIFICATION_ALREADY_EXISTS_REJECTION_LOG));
    assertThat(output.getOut()).doesNotContain(JOSE_LEMA_IDENTIFICATION);
  }

  @Test
  void traceIdIsOmittedWithoutCurrentSpan() {
    when(tracer.currentSpan()).thenReturn(null);
    when(getCustomerUseCase.get(any()))
        .thenThrow(new CustomerNotFoundException(JOSE_LEMA_CUSTOMER_ID));

    MvcTestResult result = mvc.get().uri(CUSTOMER_PATH, JOSE_LEMA_CUSTOMER_ID).exchange();

    assertThat(result).hasStatus(HttpStatus.NOT_FOUND).bodyJson().doesNotHavePath(TRACE_ID_PATH);
  }

  private MvcTestResult patchPassword(String password) {
    return mvc.patch()
        .uri(CUSTOMER_PATH, JOSE_LEMA_CUSTOMER_ID)
        .contentType(MediaType.APPLICATION_JSON)
        .content(PASSWORD_PATCH_JSON_TEMPLATE.formatted(password))
        .exchange();
  }

  private static Map<String, String> invalidField(String field, String message) {
    return Map.of(FIELD, field, MESSAGE, message);
  }

  private static Stream<Arguments> domainFailures() {
    return Stream.of(
        Arguments.of(
            new CustomerNotFoundException(JOSE_LEMA_CUSTOMER_ID),
            HttpStatus.NOT_FOUND,
            "CUSTOMER_NOT_FOUND",
            "customer-not-found",
            "No existe un cliente con el identificador " + JOSE_LEMA_CUSTOMER_ID),
        Arguments.of(
            new IdentificationAlreadyExistsException(new Identification(JOSE_LEMA_IDENTIFICATION)),
            HttpStatus.CONFLICT,
            "IDENTIFICATION_ALREADY_EXISTS",
            "identification-already-exists",
            "Ya existe un cliente con la identificación " + JOSE_LEMA_IDENTIFICATION),
        Arguments.of(
            new ConcurrentCustomerUpdateException(JOSE_LEMA_CUSTOMER_ID),
            HttpStatus.CONFLICT,
            "CONCURRENT_UPDATE",
            "concurrent-update",
            "El cliente "
                + JOSE_LEMA_CUSTOMER_ID
                + " fue modificado por otra operación. Consulte sus datos e intente nuevamente"),
        Arguments.of(
            new CustomerInactiveException(JOSE_LEMA_CUSTOMER_ID),
            HttpStatus.UNPROCESSABLE_CONTENT,
            "CUSTOMER_INACTIVE",
            "customer-inactive",
            "El cliente " + JOSE_LEMA_CUSTOMER_ID + " se encuentra inactivo"),
        Arguments.of(
            new InvalidIdentificationException(INVALID_IDENTIFICATION),
            HttpStatus.BAD_REQUEST,
            "INVALID_IDENTIFICATION",
            "invalid-identification",
            "La identificación " + INVALID_IDENTIFICATION + " no es una cédula ecuatoriana válida"),
        Arguments.of(
            new InvalidAgeException(UNDERAGE),
            HttpStatus.BAD_REQUEST,
            "INVALID_AGE",
            "invalid-age",
            "La edad " + UNDERAGE + " no es válida: el cliente debe tener entre 18 y 120 años"));
  }
}
