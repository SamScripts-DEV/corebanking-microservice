package com.samuelcuti.corebanking.account.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.samuelcuti.corebanking.account.application.port.in.GenerateAccountStatementUseCase;
import com.samuelcuti.corebanking.account.domain.exception.CustomerNotFoundException;
import com.samuelcuti.corebanking.account.domain.model.AccountStatement;
import com.samuelcuti.corebanking.account.domain.model.AccountType;
import com.samuelcuti.corebanking.account.domain.model.ReportPeriod;
import com.samuelcuti.corebanking.account.domain.model.StatementAccount;
import com.samuelcuti.corebanking.account.domain.model.StatementTransaction;
import com.samuelcuti.corebanking.account.domain.model.TransactionStatus;
import com.samuelcuti.corebanking.account.domain.model.TransactionType;
import io.micrometer.tracing.Tracer;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

@WebMvcTest(ReportController.class)
class ReportControllerTest {

  private static final String REPORTS_PATH = "/api/reportes";
  private static final String CUSTOMER_ID_PARAMETER = "clienteId";
  private static final String PERIOD_PARAMETER = "fecha";
  private static final String DOCUMENT_PERIOD_PARAMETER = "2022-02-01,2022-02-10";
  private static final String ACCOUNT_NUMBER_AS_CUSTOMER_ID = "478758";
  private static final String EMPTY_VALUE = "";

  private static final String SINGLE_DATE = "2022-02-01";
  private static final String THREE_DATES = "2022-02-01,2022-02-05,2022-02-10";
  private static final String DAY_FIRST_FROM = "10/02/2022,2022-02-10";
  private static final String NONEXISTENT_FROM = "2022-02-30,2022-03-01";
  private static final String SPACE_BEFORE_TO = "2022-02-01, 2022-02-10";
  private static final String MINIMUM_SIGNED_YEARS = "-999999999-01-01,-999999999-01-02";
  private static final String FIVE_DIGIT_SIGNED_YEARS = "+10000-01-01,+10000-01-02";
  private static final String INVERTED_PERIOD = "2022-02-10,2022-02-01";
  private static final String PERIOD_LONGER_THAN_ONE_YEAR = "2022-02-01,2023-02-01";

  private static final UUID MARIANELA_MONTALVO_ID =
      UUID.fromString("5c2d8e4f-1a3b-4c6d-9e8f-7a1b2c3d4e5f");
  private static final UUID JOSE_LEMA_ID = UUID.fromString("9a3e5c1b-7d2f-4b8a-a6e4-2c1f0d9b7e35");
  private static final String MARIANELA_MONTALVO_NAME = "Marianela Montalvo";
  private static final ReportPeriod DOCUMENT_PERIOD =
      new ReportPeriod(LocalDate.of(2022, 2, 1), LocalDate.of(2022, 2, 10));
  private static final boolean ACTIVE = true;

  private static final String MARIANELA_MONTALVO_CHECKING_NUMBER = "225487";
  private static final String MARIANELA_MONTALVO_SAVINGS_NUMBER = "496825";
  private static final BigDecimal CHECKING_INITIAL_BALANCE = new BigDecimal("100.00");
  private static final BigDecimal SAVINGS_INITIAL_BALANCE = new BigDecimal("540.00");
  private static final BigDecimal DEPOSIT_OF_600 = new BigDecimal("600.00");
  private static final BigDecimal WITHDRAWAL_OF_540 = new BigDecimal("-540.00");
  private static final BigDecimal BALANCE_AFTER_600_DEPOSIT = new BigDecimal("700.00");
  private static final BigDecimal EMPTIED_BALANCE = new BigDecimal("0.00");
  private static final UUID DEPOSIT_ID = UUID.fromString("7e4b2c9a-3f1d-4a8e-b5c6-0d2e9f1a7b38");
  private static final UUID WITHDRAWAL_ID = UUID.fromString("2c9f4e1a-6b3d-4f8a-9e2c-5d7b1a3f8e64");
  private static final Instant DEPOSIT_TIME = Instant.parse("2022-02-11T01:00:00Z");
  private static final Instant WITHDRAWAL_TIME = Instant.parse("2022-02-08T15:30:00Z");

  private static final String ROOT_PATH = "$";
  private static final String CUSTOMER_ACTIVE_PATH = "$.customer.active";
  private static final String TYPE = "type";
  private static final String TITLE = "title";
  private static final String STATUS = "status";
  private static final String DETAIL = "detail";
  private static final String INSTANCE = "instance";
  private static final String CODE = "code";
  private static final String ERRORS = "errors";
  private static final String FIELD = "field";
  private static final String MESSAGE = "message";
  private static final String CHECKING_INITIAL_BALANCE_WITH_CENTS_JSON =
      "\"initialBalance\":100.00";
  private static final String EMPTIED_AVAILABLE_BALANCE_WITH_CENTS_JSON =
      "\"availableBalance\":0.00";
  private static final String WITHDRAWAL_AMOUNT_WITH_CENTS_JSON = "\"amount\":-540.00";
  private static final String DEPOSIT_BALANCE_AFTER_WITH_CENTS_JSON = "\"balanceAfter\":700.00";

  private static final String ERROR_TYPE_BASE = "https://api.corebanking.local/errors/";
  private static final String VALIDATION_ERROR = "VALIDATION_ERROR";
  private static final String VALIDATION_ERROR_TYPE = ERROR_TYPE_BASE + "validation-error";
  private static final String VALIDATION_ERROR_DETAIL = "La solicitud contiene datos inválidos";
  private static final String MALFORMED_PERIOD_MESSAGE =
      "debe tener el formato desde,hasta con fechas aaaa-mm-dd";
  private static final String INVALID_DATE_RANGE = "INVALID_DATE_RANGE";
  private static final String INVALID_DATE_RANGE_TYPE = ERROR_TYPE_BASE + "invalid-date-range";
  private static final String INVALID_DATE_RANGE_DETAIL =
      "El rango de fechas no es válido: la fecha inicial debe ser anterior o igual a la final"
          + " y el rango no puede superar un año";
  private static final String CUSTOMER_NOT_FOUND = "CUSTOMER_NOT_FOUND";
  private static final String CUSTOMER_NOT_FOUND_TYPE = ERROR_TYPE_BASE + "customer-not-found";
  private static final String CUSTOMER_NOT_FOUND_DETAIL_PREFIX =
      "No existe un cliente con el identificador ";
  private static final String MISSING_CUSTOMER_ID_DETAIL = "El parámetro clienteId es obligatorio";
  private static final String MISSING_PERIOD_DETAIL = "El parámetro fecha es obligatorio";
  private static final String MALFORMED_CUSTOMER_ID_DETAIL =
      "El parámetro clienteId no tiene un formato válido";

  private static final String MARIANELA_MONTALVO_STATEMENT_JSON =
      """
      {
        "customer": {
          "customerId": "5c2d8e4f-1a3b-4c6d-9e8f-7a1b2c3d4e5f",
          "name": "Marianela Montalvo"
        },
        "period": {"from": "2022-02-01", "to": "2022-02-10"},
        "accounts": [
          {
            "accountNumber": "225487",
            "type": "CHECKING",
            "initialBalance": 100.00,
            "availableBalance": 700.00,
            "active": true,
            "transactions": [
              {
                "transactionId": "7e4b2c9a-3f1d-4a8e-b5c6-0d2e9f1a7b38",
                "type": "DEPOSIT",
                "amount": 600.00,
                "balanceAfter": 700.00,
                "occurredAt": "2022-02-11T01:00:00Z",
                "status": "POSTED"
              }
            ]
          },
          {
            "accountNumber": "496825",
            "type": "SAVINGS",
            "initialBalance": 540.00,
            "availableBalance": 0.00,
            "active": true,
            "transactions": [
              {
                "transactionId": "2c9f4e1a-6b3d-4f8a-9e2c-5d7b1a3f8e64",
                "type": "WITHDRAWAL",
                "amount": -540.00,
                "balanceAfter": 0.00,
                "occurredAt": "2022-02-08T15:30:00Z",
                "status": "POSTED"
              }
            ]
          }
        ]
      }
      """;

  private final MockMvcTester mvc;

  @MockitoBean private GenerateAccountStatementUseCase generateAccountStatementUseCase;
  @MockitoBean private Clock clock;
  @MockitoBean private Tracer tracer;

  @Autowired
  ReportControllerTest(MockMvcTester mvc) {
    this.mvc = mvc;
  }

  @Test
  void statementOfMarianelaMontalvoMatchesTheReportContract() {
    givenMarianelaMontalvoStatement();

    MvcTestResult result = requestReport(MARIANELA_MONTALVO_ID, DOCUMENT_PERIOD_PARAMETER);

    assertThat(result)
        .hasStatusOk()
        .hasContentTypeCompatibleWith(MediaType.APPLICATION_JSON)
        .bodyJson()
        .isEqualTo(MARIANELA_MONTALVO_STATEMENT_JSON, JsonCompareMode.STRICT);
    assertThat(result).bodyJson().doesNotHavePath(CUSTOMER_ACTIVE_PATH);
  }

  @Test
  void statementSerializesBalancesAndAmountsWithTwoDecimals() {
    givenMarianelaMontalvoStatement();

    MvcTestResult result = requestReport(MARIANELA_MONTALVO_ID, DOCUMENT_PERIOD_PARAMETER);

    assertThat(result)
        .hasStatusOk()
        .bodyText()
        .contains(
            CHECKING_INITIAL_BALANCE_WITH_CENTS_JSON,
            EMPTIED_AVAILABLE_BALANCE_WITH_CENTS_JSON,
            WITHDRAWAL_AMOUNT_WITH_CENTS_JSON,
            DEPOSIT_BALANCE_AFTER_WITH_CENTS_JSON);
  }

  @Test
  void statementRequestSendsCustomerIdAndParsedPeriodToUseCase() {
    givenMarianelaMontalvoStatement();

    MvcTestResult result = requestReport(MARIANELA_MONTALVO_ID, DOCUMENT_PERIOD_PARAMETER);

    assertThat(result).hasStatusOk();
    verify(generateAccountStatementUseCase).generate(MARIANELA_MONTALVO_ID, DOCUMENT_PERIOD);
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        SINGLE_DATE,
        THREE_DATES,
        EMPTY_VALUE,
        DAY_FIRST_FROM,
        NONEXISTENT_FROM,
        SPACE_BEFORE_TO,
        MINIMUM_SIGNED_YEARS,
        FIVE_DIGIT_SIGNED_YEARS
      })
  void malformedPeriodShouldFailAsInvalidFechaWithoutCallingUseCase(String period) {
    MvcTestResult result = requestReport(MARIANELA_MONTALVO_ID, period);

    assertThat(result)
        .hasStatus(HttpStatus.BAD_REQUEST)
        .hasContentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)
        .bodyJson()
        .extractingPath(ROOT_PATH)
        .asMap()
        .containsEntry(TYPE, VALIDATION_ERROR_TYPE)
        .containsEntry(TITLE, HttpStatus.BAD_REQUEST.getReasonPhrase())
        .containsEntry(STATUS, HttpStatus.BAD_REQUEST.value())
        .containsEntry(DETAIL, VALIDATION_ERROR_DETAIL)
        .containsEntry(INSTANCE, REPORTS_PATH)
        .containsEntry(CODE, VALIDATION_ERROR)
        .containsEntry(ERRORS, List.of(invalidField(PERIOD_PARAMETER, MALFORMED_PERIOD_MESSAGE)));
    verifyNoInteractions(generateAccountStatementUseCase);
  }

  @ParameterizedTest
  @ValueSource(strings = {INVERTED_PERIOD, PERIOD_LONGER_THAN_ONE_YEAR})
  void invalidDateRangeShouldFailWithSpanishDetailWithoutCallingUseCase(String period) {
    MvcTestResult result = requestReport(MARIANELA_MONTALVO_ID, period);

    assertThat(result)
        .hasStatus(HttpStatus.BAD_REQUEST)
        .hasContentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)
        .bodyJson()
        .extractingPath(ROOT_PATH)
        .asMap()
        .containsEntry(TYPE, INVALID_DATE_RANGE_TYPE)
        .containsEntry(TITLE, HttpStatus.BAD_REQUEST.getReasonPhrase())
        .containsEntry(STATUS, HttpStatus.BAD_REQUEST.value())
        .containsEntry(DETAIL, INVALID_DATE_RANGE_DETAIL)
        .containsEntry(INSTANCE, REPORTS_PATH)
        .containsEntry(CODE, INVALID_DATE_RANGE)
        .doesNotContainKey(ERRORS);
    verifyNoInteractions(generateAccountStatementUseCase);
  }

  @Test
  void statementShouldFailWithNotFoundWhenCustomerIsNotSynchronized() {
    when(generateAccountStatementUseCase.generate(JOSE_LEMA_ID, DOCUMENT_PERIOD))
        .thenThrow(new CustomerNotFoundException(JOSE_LEMA_ID));

    MvcTestResult result = requestReport(JOSE_LEMA_ID, DOCUMENT_PERIOD_PARAMETER);

    assertThat(result)
        .hasStatus(HttpStatus.NOT_FOUND)
        .hasContentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)
        .bodyJson()
        .extractingPath(ROOT_PATH)
        .asMap()
        .containsEntry(TYPE, CUSTOMER_NOT_FOUND_TYPE)
        .containsEntry(TITLE, HttpStatus.NOT_FOUND.getReasonPhrase())
        .containsEntry(STATUS, HttpStatus.NOT_FOUND.value())
        .containsEntry(DETAIL, CUSTOMER_NOT_FOUND_DETAIL_PREFIX + JOSE_LEMA_ID)
        .containsEntry(INSTANCE, REPORTS_PATH)
        .containsEntry(CODE, CUSTOMER_NOT_FOUND);
  }

  @ParameterizedTest
  @MethodSource("invalidRequiredParameters")
  void missingOrMalformedRequiredParameterShouldFailAsValidationErrorWithoutCallingUseCase(
      Map<String, String> parameters, String detail) {
    MvcTestResult result = requestReportWith(parameters);

    assertThat(result)
        .hasStatus(HttpStatus.BAD_REQUEST)
        .hasContentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)
        .bodyJson()
        .extractingPath(ROOT_PATH)
        .asMap()
        .containsEntry(TYPE, VALIDATION_ERROR_TYPE)
        .containsEntry(STATUS, HttpStatus.BAD_REQUEST.value())
        .containsEntry(DETAIL, detail)
        .containsEntry(INSTANCE, REPORTS_PATH)
        .containsEntry(CODE, VALIDATION_ERROR);
    verifyNoInteractions(generateAccountStatementUseCase);
  }

  private void givenMarianelaMontalvoStatement() {
    when(generateAccountStatementUseCase.generate(any(), any()))
        .thenReturn(marianelaMontalvoStatement());
  }

  private MvcTestResult requestReport(UUID customerId, String period) {
    return mvc.get()
        .uri(REPORTS_PATH)
        .param(CUSTOMER_ID_PARAMETER, customerId.toString())
        .param(PERIOD_PARAMETER, period)
        .exchange();
  }

  private MvcTestResult requestReportWith(Map<String, String> parameters) {
    MultiValueMap<String, String> query = new LinkedMultiValueMap<>();
    query.setAll(parameters);
    return mvc.get().uri(REPORTS_PATH).params(query).exchange();
  }

  private static Map<String, String> invalidField(String field, String message) {
    return Map.of(FIELD, field, MESSAGE, message);
  }

  private static AccountStatement marianelaMontalvoStatement() {
    return new AccountStatement(
        MARIANELA_MONTALVO_ID,
        MARIANELA_MONTALVO_NAME,
        DOCUMENT_PERIOD,
        List.of(
            new StatementAccount(
                MARIANELA_MONTALVO_CHECKING_NUMBER,
                AccountType.CHECKING,
                CHECKING_INITIAL_BALANCE,
                BALANCE_AFTER_600_DEPOSIT,
                ACTIVE,
                List.of(
                    new StatementTransaction(
                        DEPOSIT_ID,
                        TransactionType.DEPOSIT,
                        DEPOSIT_OF_600,
                        BALANCE_AFTER_600_DEPOSIT,
                        DEPOSIT_TIME,
                        TransactionStatus.POSTED))),
            new StatementAccount(
                MARIANELA_MONTALVO_SAVINGS_NUMBER,
                AccountType.SAVINGS,
                SAVINGS_INITIAL_BALANCE,
                EMPTIED_BALANCE,
                ACTIVE,
                List.of(
                    new StatementTransaction(
                        WITHDRAWAL_ID,
                        TransactionType.WITHDRAWAL,
                        WITHDRAWAL_OF_540,
                        EMPTIED_BALANCE,
                        WITHDRAWAL_TIME,
                        TransactionStatus.POSTED)))));
  }

  private static Stream<Arguments> invalidRequiredParameters() {
    return Stream.of(
        Arguments.of(
            Map.of(PERIOD_PARAMETER, DOCUMENT_PERIOD_PARAMETER), MISSING_CUSTOMER_ID_DETAIL),
        Arguments.of(
            Map.of(CUSTOMER_ID_PARAMETER, MARIANELA_MONTALVO_ID.toString()), MISSING_PERIOD_DETAIL),
        Arguments.of(
            Map.of(CUSTOMER_ID_PARAMETER, EMPTY_VALUE, PERIOD_PARAMETER, DOCUMENT_PERIOD_PARAMETER),
            MISSING_CUSTOMER_ID_DETAIL),
        Arguments.of(
            Map.of(
                CUSTOMER_ID_PARAMETER,
                ACCOUNT_NUMBER_AS_CUSTOMER_ID,
                PERIOD_PARAMETER,
                DOCUMENT_PERIOD_PARAMETER),
            MALFORMED_CUSTOMER_ID_DETAIL));
  }
}
