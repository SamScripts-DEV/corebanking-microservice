package com.samuelcuti.corebanking.account.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.samuelcuti.corebanking.account.application.port.in.DeactivateAccountUseCase;
import com.samuelcuti.corebanking.account.application.port.in.GetAccountUseCase;
import com.samuelcuti.corebanking.account.application.port.in.ListAccountsUseCase;
import com.samuelcuti.corebanking.account.application.port.in.OpenAccountCommand;
import com.samuelcuti.corebanking.account.application.port.in.OpenAccountUseCase;
import com.samuelcuti.corebanking.account.application.port.in.ReplaceAccountCommand;
import com.samuelcuti.corebanking.account.application.port.in.ReplaceAccountUseCase;
import com.samuelcuti.corebanking.account.application.port.in.UpdateAccountCommand;
import com.samuelcuti.corebanking.account.application.port.in.UpdateAccountUseCase;
import com.samuelcuti.corebanking.account.domain.model.Account;
import com.samuelcuti.corebanking.account.domain.model.AccountType;
import io.micrometer.tracing.Tracer;
import java.math.BigDecimal;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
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

@WebMvcTest(AccountController.class)
class AccountControllerTest {

  private static final String ACCOUNTS_PATH = "/api/cuentas";
  private static final String ACCOUNT_PATH = "/api/cuentas/{accountNumber}";
  private static final String PATH_SEPARATOR = "/";

  private static final UUID JOSE_LEMA_ID = UUID.fromString("9a3e5c1b-7d2f-4b8a-a6e4-2c1f0d9b7e35");
  private static final UUID MARIANELA_MONTALVO_ID =
      UUID.fromString("5c2d8e4f-1a3b-4c6d-9e8f-7a1b2c3d4e5f");
  private static final String JOSE_LEMA_SAVINGS_NUMBER = "478758";
  private static final String MARIANELA_MONTALVO_CHECKING_NUMBER = "225487";
  private static final String JUAN_OSORIO_SAVINGS_NUMBER = "495878";
  private static final BigDecimal JOSE_LEMA_INITIAL_BALANCE = new BigDecimal("2000");
  private static final BigDecimal MARIANELA_MONTALVO_INITIAL_BALANCE = new BigDecimal("100");
  private static final BigDecimal REPLACED_INITIAL_BALANCE = new BigDecimal("1000");

  private static final String SORT_PARAMETER = "sort";
  private static final String SIZE_PARAMETER = "size";
  private static final String ACCOUNT_NUMBER_DESCENDING = "accountNumber,desc";
  private static final String OVERSIZED_PAGE_SIZE = "500";
  private static final int FIRST_PAGE = 0;
  private static final int DEFAULT_PAGE_SIZE = 20;
  private static final int MAX_PAGE_SIZE = 100;
  private static final int STORED_ACCOUNTS = 2;
  private static final int SINGLE_PAGE = 1;
  private static final String INTERNAL_ID = "id";
  private static final Pageable FIRST_PAGE_BY_ID =
      PageRequest.of(FIRST_PAGE, DEFAULT_PAGE_SIZE, Sort.by(INTERNAL_ID));

  private static final String ROOT_PATH = "$";
  private static final String CONTENT_ACCOUNT_NUMBERS_PATH = "$.content[*].accountNumber";
  private static final String PAGE_PATH = "$.page";
  private static final String ACCOUNT_NUMBER = "accountNumber";
  private static final String TYPE = "type";
  private static final String CUSTOMER_ID = "customerId";
  private static final String ACTIVE = "active";
  private static final String SIZE = "size";
  private static final String NUMBER = "number";
  private static final String TOTAL_ELEMENTS = "totalElements";
  private static final String TOTAL_PAGES = "totalPages";
  private static final String INITIAL_BALANCE_WITH_CENTS_JSON = "\"initialBalance\":2000.00";
  private static final String AVAILABLE_BALANCE_WITH_CENTS_JSON = "\"availableBalance\":2000.00";

  private static final String JOSE_LEMA_OPENING_JSON =
      """
      {
        "accountNumber": "478758",
        "type": "Ahorro",
        "initialBalance": 2000,
        "customerId": "9a3e5c1b-7d2f-4b8a-a6e4-2c1f0d9b7e35"
      }
      """;
  private static final String FIVE_DIGIT_OPENING_JSON =
      """
      {
        "accountNumber": "47875",
        "type": "Ahorro",
        "initialBalance": 2000,
        "customerId": "9a3e5c1b-7d2f-4b8a-a6e4-2c1f0d9b7e35"
      }
      """;
  private static final String PLAZO_FIJO_OPENING_JSON =
      """
      {
        "accountNumber": "478758",
        "type": "Plazo fijo",
        "initialBalance": 2000,
        "customerId": "9a3e5c1b-7d2f-4b8a-a6e4-2c1f0d9b7e35"
      }
      """;
  private static final String OPENING_WITH_ACTIVE_FLAG_JSON =
      """
      {
        "accountNumber": "478758",
        "type": "Ahorro",
        "initialBalance": 2000,
        "customerId": "9a3e5c1b-7d2f-4b8a-a6e4-2c1f0d9b7e35",
        "active": true
      }
      """;
  private static final String REPLACEMENT_JSON =
      """
      {"type": "Corriente", "initialBalance": 1000}
      """;
  private static final String REPLACEMENT_MOVING_TO_MARIANELA_JSON =
      """
      {
        "type": "Corriente",
        "initialBalance": 1000,
        "customerId": "5c2d8e4f-1a3b-4c6d-9e8f-7a1b2c3d4e5f"
      }
      """;
  private static final String CORRIENTE_PATCH_JSON =
      """
      {"type": "Corriente"}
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
  AccountControllerTest(MockMvcTester mvc) {
    this.mvc = mvc;
  }

  @Test
  void openRespondsCreatedWithLocationAndCanonicalType() {
    when(openAccountUseCase.open(any())).thenReturn(joseLemaSavings());

    MvcTestResult result =
        mvc.post()
            .uri(ACCOUNTS_PATH)
            .contentType(MediaType.APPLICATION_JSON)
            .content(JOSE_LEMA_OPENING_JSON)
            .exchange();

    assertThat(result).hasStatus(HttpStatus.CREATED);
    assertThat(result.getResponse().getHeader(HttpHeaders.LOCATION))
        .endsWith(ACCOUNTS_PATH + PATH_SEPARATOR + JOSE_LEMA_SAVINGS_NUMBER);
    assertThat(result)
        .bodyJson()
        .extractingPath(ROOT_PATH)
        .asMap()
        .containsEntry(ACCOUNT_NUMBER, JOSE_LEMA_SAVINGS_NUMBER)
        .containsEntry(TYPE, AccountType.SAVINGS.name())
        .containsEntry(CUSTOMER_ID, JOSE_LEMA_ID.toString())
        .containsEntry(ACTIVE, true);
  }

  @Test
  void openSerializesBothBalancesWithTwoDecimals() {
    when(openAccountUseCase.open(any())).thenReturn(joseLemaSavings());

    MvcTestResult result =
        mvc.post()
            .uri(ACCOUNTS_PATH)
            .contentType(MediaType.APPLICATION_JSON)
            .content(JOSE_LEMA_OPENING_JSON)
            .exchange();

    assertThat(result)
        .hasStatus(HttpStatus.CREATED)
        .bodyText()
        .contains(INITIAL_BALANCE_WITH_CENTS_JSON, AVAILABLE_BALANCE_WITH_CENTS_JSON);
  }

  @Test
  void openSendsSavingsCommandTranslatedFromAhorro() {
    when(openAccountUseCase.open(any())).thenReturn(joseLemaSavings());
    ArgumentCaptor<OpenAccountCommand> command = ArgumentCaptor.forClass(OpenAccountCommand.class);

    MvcTestResult result =
        mvc.post()
            .uri(ACCOUNTS_PATH)
            .contentType(MediaType.APPLICATION_JSON)
            .content(JOSE_LEMA_OPENING_JSON)
            .exchange();

    assertThat(result).hasStatus(HttpStatus.CREATED);
    verify(openAccountUseCase).open(command.capture());
    assertSameValues(
        command.getValue(),
        new OpenAccountCommand(
            JOSE_LEMA_SAVINGS_NUMBER,
            AccountType.SAVINGS,
            JOSE_LEMA_INITIAL_BALANCE,
            JOSE_LEMA_ID));
  }

  @ParameterizedTest
  @MethodSource("malformedOpenings")
  void openRejectsMalformedRequestWithoutCallingUseCase(String malformedOpening) {
    MvcTestResult result =
        mvc.post()
            .uri(ACCOUNTS_PATH)
            .contentType(MediaType.APPLICATION_JSON)
            .content(malformedOpening)
            .exchange();

    assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
    verifyNoInteractions(openAccountUseCase);
  }

  @Test
  void listWithoutParametersRequestsFirstPageOfTwentySortedById() {
    givenStoredAccounts(joseLemaSavings());

    MvcTestResult result = mvc.get().uri(ACCOUNTS_PATH).exchange();

    assertThat(result).hasStatusOk();
    verify(listAccountsUseCase).list(FIRST_PAGE_BY_ID);
  }

  @Test
  void listRespondsWithContentAndPageMetadata() {
    givenStoredAccounts(joseLemaSavings(), marianelaMontalvoChecking());

    MvcTestResult result = mvc.get().uri(ACCOUNTS_PATH).exchange();

    assertThat(result).hasStatusOk();
    assertThat(result)
        .bodyJson()
        .extractingPath(CONTENT_ACCOUNT_NUMBERS_PATH)
        .asArray()
        .containsExactly(JOSE_LEMA_SAVINGS_NUMBER, MARIANELA_MONTALVO_CHECKING_NUMBER);
    assertThat(result)
        .bodyJson()
        .extractingPath(PAGE_PATH)
        .asMap()
        .containsExactlyInAnyOrderEntriesOf(
            Map.of(
                SIZE, DEFAULT_PAGE_SIZE,
                NUMBER, FIRST_PAGE,
                TOTAL_ELEMENTS, STORED_ACCOUNTS,
                TOTAL_PAGES, SINGLE_PAGE));
  }

  @Test
  void listTranslatesRequestedSortAndAddsIdTiebreaker() {
    givenStoredAccounts();

    MvcTestResult result =
        mvc.get().uri(ACCOUNTS_PATH).param(SORT_PARAMETER, ACCOUNT_NUMBER_DESCENDING).exchange();

    assertThat(result).hasStatusOk();
    verify(listAccountsUseCase)
        .list(
            PageRequest.of(
                FIRST_PAGE,
                DEFAULT_PAGE_SIZE,
                Sort.by(Order.desc(ACCOUNT_NUMBER), Order.asc(INTERNAL_ID))));
  }

  @Test
  void listCapsOversizedPageAtMaximum() {
    givenStoredAccounts();

    MvcTestResult result =
        mvc.get().uri(ACCOUNTS_PATH).param(SIZE_PARAMETER, OVERSIZED_PAGE_SIZE).exchange();

    assertThat(result).hasStatusOk();
    verify(listAccountsUseCase)
        .list(PageRequest.of(FIRST_PAGE, MAX_PAGE_SIZE, Sort.by(INTERNAL_ID)));
  }

  @Test
  void getRespondsWithAccount() {
    when(getAccountUseCase.get(MARIANELA_MONTALVO_CHECKING_NUMBER))
        .thenReturn(marianelaMontalvoChecking());

    MvcTestResult result =
        mvc.get().uri(ACCOUNT_PATH, MARIANELA_MONTALVO_CHECKING_NUMBER).exchange();

    assertThat(result).hasStatusOk();
    assertThat(result)
        .bodyJson()
        .extractingPath(ROOT_PATH)
        .asMap()
        .containsEntry(ACCOUNT_NUMBER, MARIANELA_MONTALVO_CHECKING_NUMBER)
        .containsEntry(TYPE, AccountType.CHECKING.name())
        .containsEntry(CUSTOMER_ID, MARIANELA_MONTALVO_ID.toString())
        .containsEntry(ACTIVE, true);
  }

  @Test
  void replaceTakesAccountNumberFromPathAndTranslatesCorrienteToChecking() {
    Account replaced = joseLemaSavings();
    replaced.changeType(AccountType.CHECKING);
    replaced.changeInitialBalance(REPLACED_INITIAL_BALANCE);
    when(replaceAccountUseCase.replace(any())).thenReturn(replaced);
    ArgumentCaptor<ReplaceAccountCommand> command =
        ArgumentCaptor.forClass(ReplaceAccountCommand.class);

    MvcTestResult result =
        mvc.put()
            .uri(ACCOUNT_PATH, JOSE_LEMA_SAVINGS_NUMBER)
            .contentType(MediaType.APPLICATION_JSON)
            .content(REPLACEMENT_JSON)
            .exchange();

    assertThat(result).hasStatusOk();
    assertThat(result)
        .bodyJson()
        .extractingPath(ROOT_PATH)
        .asMap()
        .containsEntry(ACCOUNT_NUMBER, JOSE_LEMA_SAVINGS_NUMBER)
        .containsEntry(TYPE, AccountType.CHECKING.name());
    verify(replaceAccountUseCase).replace(command.capture());
    assertSameValues(
        command.getValue(),
        new ReplaceAccountCommand(
            JOSE_LEMA_SAVINGS_NUMBER, AccountType.CHECKING, REPLACED_INITIAL_BALANCE));
  }

  @Test
  void replaceRejectsImmutableCustomerIdInBodyWithoutCallingUseCase() {
    MvcTestResult result =
        mvc.put()
            .uri(ACCOUNT_PATH, JOSE_LEMA_SAVINGS_NUMBER)
            .contentType(MediaType.APPLICATION_JSON)
            .content(REPLACEMENT_MOVING_TO_MARIANELA_JSON)
            .exchange();

    assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
    verifyNoInteractions(replaceAccountUseCase);
  }

  @Test
  void updateSendsOnlyTypeTranslatedFromCorriente() {
    Account updated = joseLemaSavings();
    updated.changeType(AccountType.CHECKING);
    when(updateAccountUseCase.update(any())).thenReturn(updated);

    MvcTestResult result =
        mvc.patch()
            .uri(ACCOUNT_PATH, JOSE_LEMA_SAVINGS_NUMBER)
            .contentType(MediaType.APPLICATION_JSON)
            .content(CORRIENTE_PATCH_JSON)
            .exchange();

    assertThat(result).hasStatusOk();
    verify(updateAccountUseCase)
        .update(new UpdateAccountCommand(JOSE_LEMA_SAVINGS_NUMBER, AccountType.CHECKING, null));
  }

  @Test
  void deactivateRespondsNoContent() {
    MvcTestResult result = mvc.delete().uri(ACCOUNT_PATH, JUAN_OSORIO_SAVINGS_NUMBER).exchange();

    assertThat(result).hasStatus(HttpStatus.NO_CONTENT);
    verify(deactivateAccountUseCase).deactivate(JUAN_OSORIO_SAVINGS_NUMBER);
  }

  private static Stream<String> malformedOpenings() {
    return Stream.of(
        FIVE_DIGIT_OPENING_JSON, PLAZO_FIJO_OPENING_JSON, OPENING_WITH_ACTIVE_FLAG_JSON);
  }

  private void givenStoredAccounts(Account... storedAccounts) {
    when(listAccountsUseCase.list(any()))
        .thenReturn(
            new PageImpl<>(List.of(storedAccounts), FIRST_PAGE_BY_ID, storedAccounts.length));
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

  private static Account marianelaMontalvoChecking() {
    return Account.open(
        MARIANELA_MONTALVO_CHECKING_NUMBER,
        AccountType.CHECKING,
        MARIANELA_MONTALVO_INITIAL_BALANCE,
        MARIANELA_MONTALVO_ID);
  }
}
