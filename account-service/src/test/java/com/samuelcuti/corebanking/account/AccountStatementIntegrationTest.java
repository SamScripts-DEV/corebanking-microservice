package com.samuelcuti.corebanking.account;

import static org.assertj.core.api.Assertions.assertThat;

import com.samuelcuti.corebanking.account.application.port.in.OpenAccountCommand;
import com.samuelcuti.corebanking.account.application.port.in.OpenAccountUseCase;
import com.samuelcuti.corebanking.account.application.port.in.RegisterTransactionCommand;
import com.samuelcuti.corebanking.account.application.port.in.RegisterTransactionUseCase;
import com.samuelcuti.corebanking.account.application.port.in.SynchronizeCustomerUseCase;
import com.samuelcuti.corebanking.account.domain.model.AccountType;
import com.samuelcuti.corebanking.account.domain.model.CustomerRevision;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.web.context.WebApplicationContext;

@SpringBootTest
@Import({
  TestcontainersConfiguration.class,
  CustomerEventsIntegrationTest.CustomerEventsTopicConfiguration.class,
  AdjustableClockConfiguration.class
})
class AccountStatementIntegrationTest {

  private static final String REPORTS_PATH = "/api/reportes";
  private static final String CUSTOMER_ID_PARAMETER = "clienteId";
  private static final String PERIOD_PARAMETER = "fecha";
  private static final String DOCUMENT_PERIOD = "2022-02-01,2022-02-10";
  private static final Instant DOCUMENT_DAY_AT_TEN_IN_GUAYAQUIL =
      Instant.parse("2022-02-10T15:00:00Z");
  private static final String MARIANELA_MONTALVO_NAME = "Marianela Montalvo";
  private static final String JOSE_LEMA_NAME = "Jose Lema";
  private static final long CREATED_VERSION = 1L;
  private static final boolean ACTIVE = true;
  private static final String MARIANELA_MONTALVO_CHECKING_NUMBER = "225487";
  private static final String MARIANELA_MONTALVO_SAVINGS_NUMBER = "496825";
  private static final String JOSE_LEMA_SAVINGS_NUMBER = "478758";
  private static final List<String> STATEMENT_ACCOUNT_NUMBERS =
      List.of(
          MARIANELA_MONTALVO_CHECKING_NUMBER,
          MARIANELA_MONTALVO_SAVINGS_NUMBER,
          JOSE_LEMA_SAVINGS_NUMBER);
  private static final BigDecimal CHECKING_INITIAL_BALANCE = new BigDecimal("100");
  private static final BigDecimal SAVINGS_INITIAL_BALANCE = new BigDecimal("540");
  private static final BigDecimal JOSE_LEMA_INITIAL_BALANCE = new BigDecimal("2000");
  private static final BigDecimal DEPOSIT_OF_600 = new BigDecimal("600");
  private static final BigDecimal WITHDRAWAL_OF_540 = new BigDecimal("-540");
  private static final BigDecimal WITHDRAWAL_OF_575 = new BigDecimal("-575");
  private static final String ROOT_PATH = "$";
  private static final String CODE = "code";
  private static final String DETAIL = "detail";
  private static final String INSTANCE = "instance";
  private static final String CUSTOMER_NOT_FOUND = "CUSTOMER_NOT_FOUND";
  private static final String CUSTOMER_NOT_FOUND_DETAIL_PREFIX =
      "No existe un cliente con el identificador ";
  private static final String DELETE_MOVEMENTS_OF_ACCOUNT_SQL =
      "DELETE FROM account_transaction"
          + " WHERE account_id IN (SELECT id FROM account WHERE account_number = ?)";
  private static final String DELETE_ACCOUNT_SQL = "DELETE FROM account WHERE account_number = ?";
  private static final String MARIANELA_MONTALVO_STATEMENT_TEMPLATE =
      """
      {
        "customer": {"customerId": "%s", "name": "Marianela Montalvo"},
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
                "transactionId": "%s",
                "type": "DEPOSIT",
                "amount": 600.00,
                "balanceAfter": 700.00,
                "occurredAt": "2022-02-10T15:00:00Z",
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
                "transactionId": "%s",
                "type": "WITHDRAWAL",
                "amount": -540.00,
                "balanceAfter": 0.00,
                "occurredAt": "2022-02-10T15:00:00Z",
                "status": "POSTED"
              }
            ]
          }
        ]
      }
      """;

  private final SynchronizeCustomerUseCase synchronizeCustomer;
  private final OpenAccountUseCase openAccount;
  private final RegisterTransactionUseCase registerTransaction;
  private final JdbcClient jdbcClient;
  private final AdjustableClock adjustableClock;
  private final MockMvcTester mvc;

  @Autowired
  AccountStatementIntegrationTest(
      SynchronizeCustomerUseCase synchronizeCustomer,
      OpenAccountUseCase openAccount,
      RegisterTransactionUseCase registerTransaction,
      JdbcClient jdbcClient,
      AdjustableClock adjustableClock,
      WebApplicationContext webApplicationContext) {
    this.synchronizeCustomer = synchronizeCustomer;
    this.openAccount = openAccount;
    this.registerTransaction = registerTransaction;
    this.jdbcClient = jdbcClient;
    this.adjustableClock = adjustableClock;
    this.mvc = MockMvcTester.from(webApplicationContext);
  }

  @AfterEach
  void resumeSystemClock() {
    adjustableClock.resume();
  }

  @AfterEach
  void deleteStatementAccountsWithTheirMovements() {
    STATEMENT_ACCOUNT_NUMBERS.forEach(accountNumber -> {
      jdbcClient.sql(DELETE_MOVEMENTS_OF_ACCOUNT_SQL).param(accountNumber).update();
      jdbcClient.sql(DELETE_ACCOUNT_SQL).param(accountNumber).update();
    });
  }

  @Test
  void marianelaMontalvoStatementMatchesTheDocumentAndLeavesOutJoseLemaAccount() {
    adjustableClock.fixAt(DOCUMENT_DAY_AT_TEN_IN_GUAYAQUIL);
    UUID marianelaMontalvoId = activeCustomerNamed(MARIANELA_MONTALVO_NAME);
    UUID joseLemaId = activeCustomerNamed(JOSE_LEMA_NAME);
    openAccountOf(
        marianelaMontalvoId,
        MARIANELA_MONTALVO_CHECKING_NUMBER,
        AccountType.CHECKING,
        CHECKING_INITIAL_BALANCE);
    openAccountOf(
        marianelaMontalvoId,
        MARIANELA_MONTALVO_SAVINGS_NUMBER,
        AccountType.SAVINGS,
        SAVINGS_INITIAL_BALANCE);
    openAccountOf(
        joseLemaId, JOSE_LEMA_SAVINGS_NUMBER, AccountType.SAVINGS, JOSE_LEMA_INITIAL_BALANCE);
    UUID depositId = registerMovement(MARIANELA_MONTALVO_CHECKING_NUMBER, DEPOSIT_OF_600);
    UUID withdrawalId = registerMovement(MARIANELA_MONTALVO_SAVINGS_NUMBER, WITHDRAWAL_OF_540);
    registerMovement(JOSE_LEMA_SAVINGS_NUMBER, WITHDRAWAL_OF_575);

    MvcTestResult result = requestDocumentPeriodStatementOf(marianelaMontalvoId);

    assertThat(result)
        .hasStatusOk()
        .hasContentTypeCompatibleWith(MediaType.APPLICATION_JSON)
        .bodyJson()
        .isEqualTo(
            MARIANELA_MONTALVO_STATEMENT_TEMPLATE.formatted(
                marianelaMontalvoId, depositId, withdrawalId),
            JsonCompareMode.STRICT);
  }

  @Test
  void statementOfJuanOsorioBeforeHisSnapshotArrivesShouldFailWithNotFound() {
    UUID juanOsorioId = UUID.randomUUID();

    MvcTestResult result = requestDocumentPeriodStatementOf(juanOsorioId);

    assertThat(result)
        .hasStatus(HttpStatus.NOT_FOUND)
        .hasContentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)
        .bodyJson()
        .extractingPath(ROOT_PATH)
        .asMap()
        .containsEntry(CODE, CUSTOMER_NOT_FOUND)
        .containsEntry(DETAIL, CUSTOMER_NOT_FOUND_DETAIL_PREFIX + juanOsorioId)
        .containsEntry(INSTANCE, REPORTS_PATH);
  }

  private UUID activeCustomerNamed(String name) {
    UUID customerId = UUID.randomUUID();
    synchronizeCustomer.synchronize(
        new CustomerRevision(customerId, CREATED_VERSION, name, ACTIVE, UUID.randomUUID()));
    return customerId;
  }

  private void openAccountOf(
      UUID customerId, String accountNumber, AccountType type, BigDecimal initialBalance) {
    openAccount.open(new OpenAccountCommand(accountNumber, type, initialBalance, customerId));
  }

  private UUID registerMovement(String accountNumber, BigDecimal amount) {
    return registerTransaction
        .register(new RegisterTransactionCommand(accountNumber, amount))
        .transactionId();
  }

  private MvcTestResult requestDocumentPeriodStatementOf(UUID customerId) {
    return mvc.get()
        .uri(REPORTS_PATH)
        .param(CUSTOMER_ID_PARAMETER, customerId.toString())
        .param(PERIOD_PARAMETER, DOCUMENT_PERIOD)
        .exchange();
  }
}
