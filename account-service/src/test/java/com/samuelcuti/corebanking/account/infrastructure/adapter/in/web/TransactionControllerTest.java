package com.samuelcuti.corebanking.account.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.samuelcuti.corebanking.account.application.port.in.CorrectTransactionCommand;
import com.samuelcuti.corebanking.account.application.port.in.CorrectTransactionUseCase;
import com.samuelcuti.corebanking.account.application.port.in.GetTransactionUseCase;
import com.samuelcuti.corebanking.account.application.port.in.ListTransactionsUseCase;
import com.samuelcuti.corebanking.account.application.port.in.RegisterTransactionCommand;
import com.samuelcuti.corebanking.account.application.port.in.RegisterTransactionUseCase;
import com.samuelcuti.corebanking.account.application.port.in.ReverseTransactionUseCase;
import com.samuelcuti.corebanking.account.domain.exception.DomainException;
import com.samuelcuti.corebanking.account.domain.exception.InsufficientFundsException;
import com.samuelcuti.corebanking.account.domain.exception.TransactionAlreadyReversedException;
import com.samuelcuti.corebanking.account.domain.exception.TransactionNotFoundException;
import com.samuelcuti.corebanking.account.domain.exception.TransactionNotReversibleException;
import com.samuelcuti.corebanking.account.domain.model.Account;
import com.samuelcuti.corebanking.account.domain.model.AccountType;
import com.samuelcuti.corebanking.account.domain.model.Transaction;
import com.samuelcuti.corebanking.account.domain.model.TransactionStatus;
import com.samuelcuti.corebanking.account.domain.model.TransactionType;
import io.micrometer.tracing.Tracer;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.domain.Sort.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

@WebMvcTest(TransactionController.class)
class TransactionControllerTest {

  private static final String TRANSACTIONS_PATH = "/api/movimientos";
  private static final String TRANSACTION_PATH = "/api/movimientos/{transactionId}";
  private static final String PATH_SEPARATOR = "/";

  private static final UUID JOSE_LEMA_ID = UUID.fromString("9a3e5c1b-7d2f-4b8a-a6e4-2c1f0d9b7e35");
  private static final String JOSE_LEMA_SAVINGS_NUMBER = "478758";
  private static final String ACCOUNT_NUMBER_AS_TRANSACTION_ID = JOSE_LEMA_SAVINGS_NUMBER;
  private static final BigDecimal JOSE_LEMA_INITIAL_BALANCE = new BigDecimal("2000");
  private static final BigDecimal WITHDRAWAL_OF_575 = new BigDecimal("-575");
  private static final BigDecimal DEPOSIT_OF_150 = new BigDecimal("150");
  private static final BigDecimal CORRECTED_WITHDRAWAL_OF_500 = new BigDecimal("-500");
  private static final long JOSE_LEMA_MOVEMENTS = 2L;
  private static final UUID REQUESTED_TRANSACTION_ID =
      UUID.fromString("3e7a1c9d-5b2f-4d8e-9a6c-1f4b7d2e8c53");
  private static final Instant JOSE_LEMA_WITHDRAWAL_TIME = Instant.parse("2026-02-10T14:30:00Z");
  private static final String JOSE_LEMA_WITHDRAWAL_TIME_AS_JSON = "2026-02-10T14:30:00Z";
  private static final Instant JOSE_LEMA_REVERSAL_TIME = Instant.parse("2026-02-10T14:45:00Z");
  private static final Instant JOSE_LEMA_CORRECTION_TIME = Instant.parse("2026-02-10T15:00:00Z");
  private static final Instant JOSE_LEMA_DEPOSIT_TIME = Instant.parse("2026-02-11T10:05:00Z");

  private static final String ACCOUNT_NUMBER_PARAMETER = "accountNumber";
  private static final String SORT_PARAMETER = "sort";
  private static final String SIZE_PARAMETER = "size";
  private static final String OCCURRED_AT_ASCENDING = "occurredAt,asc";
  private static final String OVERSIZED_PAGE_SIZE = "500";
  private static final int FIRST_PAGE = 0;
  private static final int DEFAULT_PAGE_SIZE = 20;
  private static final int MAX_PAGE_SIZE = 100;
  private static final String INTERNAL_ID = "id";

  private static final String ROOT_PATH = "$";
  private static final String ERRORS_PATH = "$.errors";
  private static final String CONTENT_TYPES_PATH = "$.content[*].type";
  private static final String TRANSACTION_ID = "transactionId";
  private static final String ACCOUNT_NUMBER = "accountNumber";
  private static final String TYPE = "type";
  private static final String AMOUNT = "amount";
  private static final String BALANCE_AFTER = "balanceAfter";
  private static final String OCCURRED_AT = "occurredAt";
  private static final String STATUS = "status";
  private static final String TITLE = "title";
  private static final String DETAIL = "detail";
  private static final String INSTANCE = "instance";
  private static final String CODE = "code";
  private static final String ERRORS = "errors";
  private static final String FIELD = "field";
  private static final String MESSAGE = "message";
  private static final String AMOUNT_WITH_CENTS_JSON = "\"amount\":-575.00";
  private static final String BALANCE_AFTER_WITH_CENTS_JSON = "\"balanceAfter\":1425.00";
  private static final String CORRECTED_BALANCE_AFTER_WITH_CENTS_JSON = "\"balanceAfter\":1500.00";

  private static final Sort NEWEST_FIRST =
      Sort.by(Order.desc(OCCURRED_AT), Order.desc(INTERNAL_ID));
  private static final Pageable FIRST_PAGE_NEWEST_FIRST =
      PageRequest.of(FIRST_PAGE, DEFAULT_PAGE_SIZE, NEWEST_FIRST);

  private static final String ZERO = "0";
  private static final String ZERO_WITH_CENTS = "0.00";
  private static final String THREE_DECIMALS = "-575.123";
  private static final String NON_ZERO_MESSAGE = "debe ser distinto de cero";
  private static final String DIGITS_MESSAGE =
      "debe tener como máximo 13 dígitos enteros y 2 decimales";
  private static final String NOT_NULL_MESSAGE = "es obligatorio";
  private static final String UNSUPPORTED_SORT_MESSAGE = "solo se puede ordenar por occurredAt";
  private static final String UNREADABLE_BODY_DETAIL =
      "El cuerpo de la solicitud no es un JSON válido o contiene valores no permitidos";
  private static final String MALFORMED_TRANSACTION_ID_DETAIL =
      "El parámetro transactionId no tiene un formato válido";

  private static final String ERROR_TYPE_BASE = "https://api.corebanking.local/errors/";
  private static final String VALIDATION_ERROR = "VALIDATION_ERROR";
  private static final String VALIDATION_ERROR_TYPE = ERROR_TYPE_BASE + "validation-error";
  private static final String VALIDATION_ERROR_DETAIL = "La solicitud contiene datos inválidos";

  private static final String JOSE_LEMA_WITHDRAWAL_JSON =
      """
      {"accountNumber": "478758", "amount": -575}
      """;
  private static final String JUAN_OSORIO_UNCOVERED_WITHDRAWAL_JSON =
      """
      {"accountNumber": "495878", "amount": -200}
      """;
  private static final String REGISTRATION_JSON_TEMPLATE =
      """
      {"accountNumber": "478758", "amount": %s}
      """;
  private static final String CORRECTION_JSON_TEMPLATE =
      """
      {"amount": %s}
      """;
  private static final String CORRECTION_TO_500_JSON =
      """
      {"amount": -500}
      """;
  private static final String CORRECTION_MOVING_TO_MARIANELA_JSON =
      """
      {"accountNumber": "225487", "amount": -500}
      """;
  private static final String EMPTY_JSON = "{}";

  private final MockMvcTester mvc;

  @MockitoBean private RegisterTransactionUseCase registerTransactionUseCase;
  @MockitoBean private GetTransactionUseCase getTransactionUseCase;
  @MockitoBean private ListTransactionsUseCase listTransactionsUseCase;
  @MockitoBean private CorrectTransactionUseCase correctTransactionUseCase;
  @MockitoBean private ReverseTransactionUseCase reverseTransactionUseCase;
  @MockitoBean private Clock clock;
  @MockitoBean private Tracer tracer;

  @Autowired
  TransactionControllerTest(MockMvcTester mvc) {
    this.mvc = mvc;
  }

  @Test
  void registerRespondsCreatedWithLocationAndTheSevenPublicFields() {
    Transaction withdrawal = joseLemaWithdrawal();
    when(registerTransactionUseCase.register(any())).thenReturn(withdrawal);

    MvcTestResult result = postRegistration(JOSE_LEMA_WITHDRAWAL_JSON);

    assertThat(result).hasStatus(HttpStatus.CREATED);
    assertThat(result.getResponse().getHeader(HttpHeaders.LOCATION))
        .endsWith(TRANSACTIONS_PATH + PATH_SEPARATOR + withdrawal.transactionId());
    assertThat(result)
        .bodyJson()
        .extractingPath(ROOT_PATH)
        .asMap()
        .containsOnlyKeys(
            TRANSACTION_ID, ACCOUNT_NUMBER, TYPE, AMOUNT, BALANCE_AFTER, OCCURRED_AT, STATUS)
        .containsEntry(TRANSACTION_ID, withdrawal.transactionId().toString())
        .containsEntry(ACCOUNT_NUMBER, JOSE_LEMA_SAVINGS_NUMBER)
        .containsEntry(TYPE, TransactionType.WITHDRAWAL.name())
        .containsEntry(OCCURRED_AT, JOSE_LEMA_WITHDRAWAL_TIME_AS_JSON)
        .containsEntry(STATUS, TransactionStatus.POSTED.name());
  }

  @Test
  void registerSerializesAmountAndBalanceAfterWithTwoDecimals() {
    when(registerTransactionUseCase.register(any())).thenReturn(joseLemaWithdrawal());

    MvcTestResult result = postRegistration(JOSE_LEMA_WITHDRAWAL_JSON);

    assertThat(result)
        .hasStatus(HttpStatus.CREATED)
        .bodyText()
        .contains(AMOUNT_WITH_CENTS_JSON, BALANCE_AFTER_WITH_CENTS_JSON);
  }

  @Test
  void registerSendsAccountNumberAndSignedAmountToUseCase() {
    when(registerTransactionUseCase.register(any())).thenReturn(joseLemaWithdrawal());
    ArgumentCaptor<RegisterTransactionCommand> command =
        ArgumentCaptor.forClass(RegisterTransactionCommand.class);

    MvcTestResult result = postRegistration(JOSE_LEMA_WITHDRAWAL_JSON);

    assertThat(result).hasStatus(HttpStatus.CREATED);
    verify(registerTransactionUseCase).register(command.capture());
    assertSameValues(
        command.getValue(),
        new RegisterTransactionCommand(JOSE_LEMA_SAVINGS_NUMBER, WITHDRAWAL_OF_575));
  }

  @Test
  void listWithoutAccountNumberRequestsNewestFirstAcrossAccounts() {
    givenNoTransactions();

    MvcTestResult result = mvc.get().uri(TRANSACTIONS_PATH).exchange();

    assertThat(result).hasStatusOk();
    verify(listTransactionsUseCase).list(FIRST_PAGE_NEWEST_FIRST);
    verify(listTransactionsUseCase, never()).listByAccount(any(), any());
  }

  @Test
  void listWithAccountNumberRespondsWithMovementsOfThatAccount() {
    Account joseLema = joseLemaSavings();
    Transaction withdrawal = joseLema.apply(WITHDRAWAL_OF_575, JOSE_LEMA_WITHDRAWAL_TIME);
    Transaction deposit = joseLema.apply(DEPOSIT_OF_150, JOSE_LEMA_DEPOSIT_TIME);
    when(listTransactionsUseCase.listByAccount(any(), any()))
        .thenReturn(
            new PageImpl<>(
                List.of(deposit, withdrawal), FIRST_PAGE_NEWEST_FIRST, JOSE_LEMA_MOVEMENTS));

    MvcTestResult result =
        mvc.get()
            .uri(TRANSACTIONS_PATH)
            .param(ACCOUNT_NUMBER_PARAMETER, JOSE_LEMA_SAVINGS_NUMBER)
            .exchange();

    assertThat(result).hasStatusOk();
    assertThat(result)
        .bodyJson()
        .extractingPath(CONTENT_TYPES_PATH)
        .asArray()
        .containsExactly(TransactionType.DEPOSIT.name(), TransactionType.WITHDRAWAL.name());
    verify(listTransactionsUseCase)
        .listByAccount(JOSE_LEMA_SAVINGS_NUMBER, FIRST_PAGE_NEWEST_FIRST);
    verify(listTransactionsUseCase, never()).list(any());
  }

  @Test
  void listAppliesRequestedAscendingOrderToOccurredAtAndIdTiebreaker() {
    givenNoTransactions();

    MvcTestResult result =
        mvc.get().uri(TRANSACTIONS_PATH).param(SORT_PARAMETER, OCCURRED_AT_ASCENDING).exchange();

    assertThat(result).hasStatusOk();
    verify(listTransactionsUseCase)
        .list(
            PageRequest.of(
                FIRST_PAGE,
                DEFAULT_PAGE_SIZE,
                Sort.by(Order.asc(OCCURRED_AT), Order.asc(INTERNAL_ID))));
  }

  @Test
  void listCapsOversizedPageAtMaximum() {
    givenNoTransactions();

    MvcTestResult result =
        mvc.get().uri(TRANSACTIONS_PATH).param(SIZE_PARAMETER, OVERSIZED_PAGE_SIZE).exchange();

    assertThat(result).hasStatusOk();
    verify(listTransactionsUseCase).list(PageRequest.of(FIRST_PAGE, MAX_PAGE_SIZE, NEWEST_FIRST));
  }

  @Test
  void getRespondsWithReversedWithdrawalKeptInHistory() {
    Account joseLema = joseLemaSavings();
    Transaction withdrawal = joseLema.apply(WITHDRAWAL_OF_575, JOSE_LEMA_WITHDRAWAL_TIME);
    joseLema.reverse(withdrawal, JOSE_LEMA_REVERSAL_TIME);
    when(getTransactionUseCase.get(withdrawal.transactionId())).thenReturn(withdrawal);

    MvcTestResult result = mvc.get().uri(TRANSACTION_PATH, withdrawal.transactionId()).exchange();

    assertThat(result).hasStatusOk();
    assertThat(result)
        .bodyJson()
        .extractingPath(ROOT_PATH)
        .asMap()
        .containsEntry(TRANSACTION_ID, withdrawal.transactionId().toString())
        .containsEntry(ACCOUNT_NUMBER, JOSE_LEMA_SAVINGS_NUMBER)
        .containsEntry(TYPE, TransactionType.WITHDRAWAL.name())
        .containsEntry(STATUS, TransactionStatus.REVERSED.name());
  }

  @Test
  void correctSendsPathIdWithNewAmountAndRespondsWithReplacement() {
    Transaction replacement =
        joseLemaSavings().apply(CORRECTED_WITHDRAWAL_OF_500, JOSE_LEMA_CORRECTION_TIME);
    when(correctTransactionUseCase.correct(any())).thenReturn(replacement);
    ArgumentCaptor<CorrectTransactionCommand> command =
        ArgumentCaptor.forClass(CorrectTransactionCommand.class);

    MvcTestResult result = putCorrection(REQUESTED_TRANSACTION_ID, CORRECTION_TO_500_JSON);

    assertThat(result).hasStatusOk().bodyText().contains(CORRECTED_BALANCE_AFTER_WITH_CENTS_JSON);
    assertThat(result)
        .bodyJson()
        .extractingPath(ROOT_PATH)
        .asMap()
        .containsEntry(TRANSACTION_ID, replacement.transactionId().toString())
        .containsEntry(TYPE, TransactionType.WITHDRAWAL.name())
        .containsEntry(STATUS, TransactionStatus.POSTED.name());
    verify(correctTransactionUseCase).correct(command.capture());
    assertSameValues(
        command.getValue(),
        new CorrectTransactionCommand(REQUESTED_TRANSACTION_ID, CORRECTED_WITHDRAWAL_OF_500));
  }

  @Test
  void reverseRespondsNoContent() {
    MvcTestResult result = mvc.delete().uri(TRANSACTION_PATH, REQUESTED_TRANSACTION_ID).exchange();

    assertThat(result).hasStatus(HttpStatus.NO_CONTENT);
    verify(reverseTransactionUseCase).reverse(REQUESTED_TRANSACTION_ID);
  }

  @ParameterizedTest
  @MethodSource("domainFailures")
  void domainExceptionBecomesProblemDetailWithItsStatusCodeAndSpanishDetail(
      TransactionOperation operation,
      DomainException failure,
      HttpStatus status,
      String code,
      String slug,
      String detail) {
    givenOperationFails(operation, failure);

    MvcTestResult result = perform(operation);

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
        .containsEntry(INSTANCE, expectedInstance(operation))
        .containsEntry(CODE, code);
  }

  @ParameterizedTest
  @MethodSource("invalidAmounts")
  void invalidAmountIsReportedByNameWithoutCallingUseCase(
      TransactionOperation operation, String amount, String message) {
    MvcTestResult result = submitAmount(operation, amount);

    assertThat(result)
        .hasStatus(HttpStatus.BAD_REQUEST)
        .bodyJson()
        .extractingPath(ROOT_PATH)
        .asMap()
        .containsEntry(TYPE, VALIDATION_ERROR_TYPE)
        .containsEntry(DETAIL, VALIDATION_ERROR_DETAIL)
        .containsEntry(CODE, VALIDATION_ERROR)
        .containsEntry(ERRORS, List.of(invalidField(AMOUNT, message)));
    verifyNoInteractions(registerTransactionUseCase, correctTransactionUseCase);
  }

  @Test
  void registrationWithoutValuesReportsEveryFieldAsMandatory() {
    MvcTestResult result = postRegistration(EMPTY_JSON);

    assertThat(result)
        .hasStatus(HttpStatus.BAD_REQUEST)
        .bodyJson()
        .extractingPath(ERRORS_PATH)
        .asArray()
        .containsExactlyInAnyOrder(
            invalidField(ACCOUNT_NUMBER, NOT_NULL_MESSAGE), invalidField(AMOUNT, NOT_NULL_MESSAGE));
    verifyNoInteractions(registerTransactionUseCase);
  }

  @Test
  void correctionMovingToAnotherAccountIsUnreadableWithoutCallingUseCase() {
    MvcTestResult result =
        putCorrection(REQUESTED_TRANSACTION_ID, CORRECTION_MOVING_TO_MARIANELA_JSON);

    assertThat(result)
        .hasStatus(HttpStatus.BAD_REQUEST)
        .bodyJson()
        .extractingPath(ROOT_PATH)
        .asMap()
        .containsEntry(TYPE, VALIDATION_ERROR_TYPE)
        .containsEntry(DETAIL, UNREADABLE_BODY_DETAIL)
        .containsEntry(CODE, VALIDATION_ERROR);
    verifyNoInteractions(correctTransactionUseCase);
  }

  @Test
  void reverseRejectsMalformedTransactionIdWithoutCallingUseCase() {
    MvcTestResult result =
        mvc.delete().uri(TRANSACTION_PATH, ACCOUNT_NUMBER_AS_TRANSACTION_ID).exchange();

    assertThat(result)
        .hasStatus(HttpStatus.BAD_REQUEST)
        .bodyJson()
        .extractingPath(ROOT_PATH)
        .asMap()
        .containsEntry(TYPE, VALIDATION_ERROR_TYPE)
        .containsEntry(DETAIL, MALFORMED_TRANSACTION_ID_DETAIL)
        .containsEntry(CODE, VALIDATION_ERROR);
    verifyNoInteractions(reverseTransactionUseCase);
  }

  @Test
  void sortByAmountIsRejectedListingOccurredAt() {
    MvcTestResult result =
        mvc.get().uri(TRANSACTIONS_PATH).param(SORT_PARAMETER, AMOUNT).exchange();

    assertThat(result)
        .hasStatus(HttpStatus.BAD_REQUEST)
        .bodyJson()
        .extractingPath(ROOT_PATH)
        .asMap()
        .containsEntry(TYPE, VALIDATION_ERROR_TYPE)
        .containsEntry(CODE, VALIDATION_ERROR)
        .containsEntry(ERRORS, List.of(invalidField(SORT_PARAMETER, UNSUPPORTED_SORT_MESSAGE)));
    verifyNoInteractions(listTransactionsUseCase);
  }

  private void givenNoTransactions() {
    when(listTransactionsUseCase.list(any())).thenReturn(Page.empty(FIRST_PAGE_NEWEST_FIRST));
  }

  private void givenOperationFails(TransactionOperation operation, DomainException failure) {
    switch (operation) {
      case REGISTER -> when(registerTransactionUseCase.register(any())).thenThrow(failure);
      case GET -> when(getTransactionUseCase.get(REQUESTED_TRANSACTION_ID)).thenThrow(failure);
      case CORRECT -> when(correctTransactionUseCase.correct(any())).thenThrow(failure);
      case REVERSE ->
          doThrow(failure).when(reverseTransactionUseCase).reverse(REQUESTED_TRANSACTION_ID);
    }
  }

  private MvcTestResult perform(TransactionOperation operation) {
    return switch (operation) {
      case REGISTER -> postRegistration(JUAN_OSORIO_UNCOVERED_WITHDRAWAL_JSON);
      case GET -> mvc.get().uri(TRANSACTION_PATH, REQUESTED_TRANSACTION_ID).exchange();
      case CORRECT -> putCorrection(REQUESTED_TRANSACTION_ID, CORRECTION_TO_500_JSON);
      case REVERSE -> mvc.delete().uri(TRANSACTION_PATH, REQUESTED_TRANSACTION_ID).exchange();
    };
  }

  private MvcTestResult submitAmount(TransactionOperation operation, String amount) {
    if (operation == TransactionOperation.REGISTER) {
      return postRegistration(REGISTRATION_JSON_TEMPLATE.formatted(amount));
    }
    return putCorrection(REQUESTED_TRANSACTION_ID, CORRECTION_JSON_TEMPLATE.formatted(amount));
  }

  private MvcTestResult postRegistration(String registration) {
    return mvc.post()
        .uri(TRANSACTIONS_PATH)
        .contentType(MediaType.APPLICATION_JSON)
        .content(registration)
        .exchange();
  }

  private MvcTestResult putCorrection(UUID transactionId, String correction) {
    return mvc.put()
        .uri(TRANSACTION_PATH, transactionId)
        .contentType(MediaType.APPLICATION_JSON)
        .content(correction)
        .exchange();
  }

  private static String expectedInstance(TransactionOperation operation) {
    if (operation == TransactionOperation.REGISTER) {
      return TRANSACTIONS_PATH;
    }
    return TRANSACTIONS_PATH + PATH_SEPARATOR + REQUESTED_TRANSACTION_ID;
  }

  private static Map<String, String> invalidField(String field, String message) {
    return Map.of(FIELD, field, MESSAGE, message);
  }

  private static void assertSameValues(Object actual, Object expected) {
    assertThat(actual)
        .usingRecursiveComparison()
        .withComparatorForType(BigDecimal::compareTo, BigDecimal.class)
        .isEqualTo(expected);
  }

  private static Account joseLemaSavings() {
    return Account.open(
        JOSE_LEMA_SAVINGS_NUMBER, AccountType.SAVINGS, JOSE_LEMA_INITIAL_BALANCE, JOSE_LEMA_ID);
  }

  private static Transaction joseLemaWithdrawal() {
    return joseLemaSavings().apply(WITHDRAWAL_OF_575, JOSE_LEMA_WITHDRAWAL_TIME);
  }

  private static Stream<Arguments> invalidAmounts() {
    return Stream.of(
        Arguments.of(TransactionOperation.REGISTER, ZERO, NON_ZERO_MESSAGE),
        Arguments.of(TransactionOperation.REGISTER, ZERO_WITH_CENTS, NON_ZERO_MESSAGE),
        Arguments.of(TransactionOperation.CORRECT, ZERO_WITH_CENTS, NON_ZERO_MESSAGE),
        Arguments.of(TransactionOperation.CORRECT, THREE_DECIMALS, DIGITS_MESSAGE));
  }

  private static Stream<Arguments> domainFailures() {
    return Stream.of(
        Arguments.of(
            TransactionOperation.REGISTER,
            new InsufficientFundsException(),
            HttpStatus.UNPROCESSABLE_CONTENT,
            "INSUFFICIENT_FUNDS",
            "insufficient-funds",
            "Saldo no disponible"),
        Arguments.of(
            TransactionOperation.GET,
            new TransactionNotFoundException(REQUESTED_TRANSACTION_ID),
            HttpStatus.NOT_FOUND,
            "TRANSACTION_NOT_FOUND",
            "transaction-not-found",
            "No existe el movimiento " + REQUESTED_TRANSACTION_ID),
        Arguments.of(
            TransactionOperation.REVERSE,
            new TransactionAlreadyReversedException(REQUESTED_TRANSACTION_ID),
            HttpStatus.CONFLICT,
            "TRANSACTION_ALREADY_REVERSED",
            "transaction-already-reversed",
            "El movimiento " + REQUESTED_TRANSACTION_ID + " ya fue reversado"),
        Arguments.of(
            TransactionOperation.CORRECT,
            new TransactionNotReversibleException(REQUESTED_TRANSACTION_ID),
            HttpStatus.CONFLICT,
            "TRANSACTION_NOT_REVERSIBLE",
            "transaction-not-reversible",
            "El movimiento " + REQUESTED_TRANSACTION_ID + " es un reverso y no puede reversarse"));
  }

  private enum TransactionOperation {
    REGISTER,
    GET,
    CORRECT,
    REVERSE
  }
}
