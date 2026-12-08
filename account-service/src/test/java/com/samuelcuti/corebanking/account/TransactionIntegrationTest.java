package com.samuelcuti.corebanking.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.Assertions.tuple;

import com.samuelcuti.corebanking.account.application.port.in.CorrectTransactionCommand;
import com.samuelcuti.corebanking.account.application.port.in.CorrectTransactionUseCase;
import com.samuelcuti.corebanking.account.application.port.in.OpenAccountCommand;
import com.samuelcuti.corebanking.account.application.port.in.OpenAccountUseCase;
import com.samuelcuti.corebanking.account.application.port.in.RegisterTransactionCommand;
import com.samuelcuti.corebanking.account.application.port.in.RegisterTransactionUseCase;
import com.samuelcuti.corebanking.account.application.port.in.SynchronizeCustomerUseCase;
import com.samuelcuti.corebanking.account.domain.exception.InsufficientFundsException;
import com.samuelcuti.corebanking.account.domain.model.AccountType;
import com.samuelcuti.corebanking.account.domain.model.CustomerRevision;
import com.samuelcuti.corebanking.account.domain.model.Transaction;
import com.samuelcuti.corebanking.account.domain.model.TransactionStatus;
import com.samuelcuti.corebanking.account.domain.model.TransactionType;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

@SpringBootTest
@Import({
  TestcontainersConfiguration.class,
  CustomerEventsIntegrationTest.CustomerEventsTopicConfiguration.class,
  AdjustableClockConfiguration.class
})
class TransactionIntegrationTest {

  private static final String JOSE_LEMA_NAME = "Jose Lema";
  private static final String JUAN_OSORIO_NAME = "Juan Osorio";
  private static final long CREATED_VERSION = 1L;
  private static final boolean ACTIVE = true;
  private static final String JOSE_LEMA_CHECKING_NUMBER = "585545";
  private static final String JOSE_LEMA_SAVINGS_NUMBER = "478758";
  private static final String JUAN_OSORIO_SAVINGS_NUMBER = "495878";
  private static final List<String> CHALLENGE_ACCOUNT_NUMBERS =
      List.of(JOSE_LEMA_CHECKING_NUMBER, JOSE_LEMA_SAVINGS_NUMBER, JUAN_OSORIO_SAVINGS_NUMBER);
  private static final BigDecimal JOSE_LEMA_CHECKING_INITIAL_BALANCE = new BigDecimal("1000");
  private static final BigDecimal WITHDRAWAL_OF_30 = new BigDecimal("-30");
  private static final BigDecimal JOSE_LEMA_CHECKING_FINAL_BALANCE = new BigDecimal("10.00");
  private static final int SIMULTANEOUS_WITHDRAWALS = 50;
  private static final int EXPECTED_APPROVED_WITHDRAWALS = 33;
  private static final int EXPECTED_REJECTED_WITHDRAWALS = 17;
  private static final Duration WITHDRAWALS_DEADLINE = Duration.ofSeconds(60);
  private static final String ONLY_INSUFFICIENT_FUNDS_REJECTIONS =
      "every rejected withdrawal must fail with InsufficientFundsException";
  private static final BigDecimal JOSE_LEMA_SAVINGS_INITIAL_BALANCE = new BigDecimal("2000");
  private static final BigDecimal WITHDRAWAL_OF_575 = new BigDecimal("-575");
  private static final BigDecimal REFUND_OF_575 = new BigDecimal("575");
  private static final BigDecimal JOSE_LEMA_BALANCE_AFTER_575_WITHDRAWAL = new BigDecimal("1425");
  private static final BigDecimal WITHDRAWAL_OF_500 = new BigDecimal("-500");
  private static final BigDecimal JOSE_LEMA_BALANCE_AFTER_CORRECTION = new BigDecimal("1500");
  private static final BigDecimal DEPOSIT_OF_150 = new BigDecimal("150");
  private static final BigDecimal JUAN_OSORIO_BALANCE_AFTER_DEPOSIT = new BigDecimal("150");
  private static final BigDecimal WITHDRAWAL_OF_200 = new BigDecimal("-200");
  private static final int MONEY_SCALE = 2;
  private static final String MOVEMENTS_OF_ACCOUNT_SQL =
      "SELECT movement.transaction_id, movement.type, movement.amount, movement.balance_after,"
          + " movement.status, original.transaction_id AS reversed_transaction_id"
          + " FROM account_transaction movement"
          + " JOIN account ON account.id = movement.account_id"
          + " LEFT JOIN account_transaction original ON original.id = movement.reversal_of"
          + " WHERE account.account_number = ?"
          + " ORDER BY movement.id";
  private static final String AVAILABLE_BALANCE_SQL =
      "SELECT available_balance FROM account WHERE account_number = ?";
  private static final String DELETE_MOVEMENTS_OF_ACCOUNT_SQL =
      "DELETE FROM account_transaction"
          + " WHERE account_id IN (SELECT id FROM account WHERE account_number = ?)";
  private static final String DELETE_ACCOUNT_SQL = "DELETE FROM account WHERE account_number = ?";
  private static final String TRANSACTION_ID_COLUMN = "transaction_id";
  private static final String TYPE_COLUMN = "type";
  private static final String AMOUNT_COLUMN = "amount";
  private static final String BALANCE_AFTER_COLUMN = "balance_after";
  private static final String STATUS_COLUMN = "status";
  private static final String REVERSED_TRANSACTION_ID_COLUMN = "reversed_transaction_id";

  private final SynchronizeCustomerUseCase synchronizeCustomer;
  private final OpenAccountUseCase openAccount;
  private final RegisterTransactionUseCase registerTransaction;
  private final CorrectTransactionUseCase correctTransaction;
  private final JdbcClient jdbcClient;

  @Autowired
  TransactionIntegrationTest(
      SynchronizeCustomerUseCase synchronizeCustomer,
      OpenAccountUseCase openAccount,
      RegisterTransactionUseCase registerTransaction,
      CorrectTransactionUseCase correctTransaction,
      JdbcClient jdbcClient) {
    this.synchronizeCustomer = synchronizeCustomer;
    this.openAccount = openAccount;
    this.registerTransaction = registerTransaction;
    this.correctTransaction = correctTransaction;
    this.jdbcClient = jdbcClient;
  }

  @AfterEach
  void deleteChallengeAccountsWithTheirMovements() {
    CHALLENGE_ACCOUNT_NUMBERS.forEach(accountNumber -> {
      jdbcClient.sql(DELETE_MOVEMENTS_OF_ACCOUNT_SQL).param(accountNumber).update();
      jdbcClient.sql(DELETE_ACCOUNT_SQL).param(accountNumber).update();
    });
  }

  @Test
  void fiftySimultaneousWithdrawalsOf30FromBalanceOf1000Approve33AndLeave10()
      throws InterruptedException {
    openAccountOfActiveCustomer(
        JOSE_LEMA_NAME,
        JOSE_LEMA_CHECKING_NUMBER,
        AccountType.CHECKING,
        JOSE_LEMA_CHECKING_INITIAL_BALANCE);

    List<WithdrawalAttempt> attempts = simultaneousWithdrawalsOf30FromJoseLemaChecking();

    assertThat(attempts)
        .filteredOn(WithdrawalAttempt::rejected)
        .extracting(WithdrawalAttempt::failure)
        .as(ONLY_INSUFFICIENT_FUNDS_REJECTIONS)
        .allSatisfy(
            failure -> assertThat(failure).isExactlyInstanceOf(InsufficientFundsException.class))
        .hasSize(EXPECTED_REJECTED_WITHDRAWALS);
    assertThat(attempts)
        .filteredOn(WithdrawalAttempt::approved)
        .hasSize(EXPECTED_APPROVED_WITHDRAWALS);
    assertThat(availableBalanceOf(JOSE_LEMA_CHECKING_NUMBER))
        .isEqualByComparingTo(JOSE_LEMA_CHECKING_FINAL_BALANCE)
        .hasScaleOf(MONEY_SCALE);
    List<StoredMovement> movements = movementsOf(JOSE_LEMA_CHECKING_NUMBER);
    assertThat(movements)
        .extracting(StoredMovement::type, StoredMovement::status)
        .containsOnly(tuple(TransactionType.WITHDRAWAL, TransactionStatus.POSTED));
    assertThat(movements)
        .extracting(StoredMovement::amount)
        .usingElementComparator(BigDecimal::compareTo)
        .containsOnly(WITHDRAWAL_OF_30);
    assertThat(movements)
        .extracting(StoredMovement::balanceAfter)
        .usingElementComparator(BigDecimal::compareTo)
        .containsExactlyElementsOf(balancesAfterEachApprovedWithdrawal());
  }

  @Test
  void correctingJoseLemaWithdrawalOf575To500ReversesItPostsTheNewWithdrawalAndLeaves1500() {
    openAccountOfActiveCustomer(
        JOSE_LEMA_NAME,
        JOSE_LEMA_SAVINGS_NUMBER,
        AccountType.SAVINGS,
        JOSE_LEMA_SAVINGS_INITIAL_BALANCE);
    UUID withdrawalId =
        registerTransaction
            .register(new RegisterTransactionCommand(JOSE_LEMA_SAVINGS_NUMBER, WITHDRAWAL_OF_575))
            .transactionId();

    Transaction replacement =
        correctTransaction.correct(new CorrectTransactionCommand(withdrawalId, WITHDRAWAL_OF_500));

    List<StoredMovement> movements = movementsOf(JOSE_LEMA_SAVINGS_NUMBER);
    assertThat(movements)
        .satisfiesExactly(
            original ->
                assertMovement(
                    original,
                    TransactionType.WITHDRAWAL,
                    WITHDRAWAL_OF_575,
                    JOSE_LEMA_BALANCE_AFTER_575_WITHDRAWAL,
                    TransactionStatus.REVERSED),
            reversal -> {
              assertMovement(
                  reversal,
                  TransactionType.REVERSAL,
                  REFUND_OF_575,
                  JOSE_LEMA_SAVINGS_INITIAL_BALANCE,
                  TransactionStatus.POSTED);
              assertThat(reversal.reversedTransactionId()).isEqualTo(withdrawalId);
            },
            newWithdrawal ->
                assertMovement(
                    newWithdrawal,
                    TransactionType.WITHDRAWAL,
                    WITHDRAWAL_OF_500,
                    JOSE_LEMA_BALANCE_AFTER_CORRECTION,
                    TransactionStatus.POSTED));
    assertThat(movements)
        .extracting(StoredMovement::transactionId)
        .startsWith(withdrawalId)
        .endsWith(replacement.transactionId());
    assertThat(availableBalanceOf(JOSE_LEMA_SAVINGS_NUMBER))
        .isEqualByComparingTo(JOSE_LEMA_BALANCE_AFTER_CORRECTION)
        .hasScaleOf(MONEY_SCALE);
  }

  @Test
  void correctionWithoutFundsForTheNewAmountRollsBackTheReversalAndKeepsJuanOsorioDepositPosted() {
    openAccountOfActiveCustomer(
        JUAN_OSORIO_NAME, JUAN_OSORIO_SAVINGS_NUMBER, AccountType.SAVINGS, BigDecimal.ZERO);
    UUID depositId =
        registerTransaction
            .register(new RegisterTransactionCommand(JUAN_OSORIO_SAVINGS_NUMBER, DEPOSIT_OF_150))
            .transactionId();
    CorrectTransactionCommand uncoveredCorrection =
        new CorrectTransactionCommand(depositId, WITHDRAWAL_OF_200);

    Throwable rejection = catchThrowable(() -> correctTransaction.correct(uncoveredCorrection));

    assertThat(rejection).isExactlyInstanceOf(InsufficientFundsException.class);
    assertThat(movementsOf(JUAN_OSORIO_SAVINGS_NUMBER))
        .singleElement()
        .satisfies(deposit -> {
          assertThat(deposit.transactionId()).isEqualTo(depositId);
          assertMovement(
              deposit,
              TransactionType.DEPOSIT,
              DEPOSIT_OF_150,
              JUAN_OSORIO_BALANCE_AFTER_DEPOSIT,
              TransactionStatus.POSTED);
        });
    assertThat(availableBalanceOf(JUAN_OSORIO_SAVINGS_NUMBER))
        .isEqualByComparingTo(JUAN_OSORIO_BALANCE_AFTER_DEPOSIT);
  }

  private List<WithdrawalAttempt> simultaneousWithdrawalsOf30FromJoseLemaChecking()
      throws InterruptedException {
    CountDownLatch allReady = new CountDownLatch(SIMULTANEOUS_WITHDRAWALS);
    List<Callable<WithdrawalAttempt>> withdrawals =
        Collections.nCopies(SIMULTANEOUS_WITHDRAWALS, withdrawalOf30OnceAllAreReady(allReady));
    try (ExecutorService virtualThreads = Executors.newVirtualThreadPerTaskExecutor()) {
      return virtualThreads
          .invokeAll(withdrawals, WITHDRAWALS_DEADLINE.toSeconds(), TimeUnit.SECONDS)
          .stream()
          .map(Future::resultNow)
          .toList();
    }
  }

  private Callable<WithdrawalAttempt> withdrawalOf30OnceAllAreReady(CountDownLatch allReady) {
    RegisterTransactionCommand withdrawalOf30 =
        new RegisterTransactionCommand(JOSE_LEMA_CHECKING_NUMBER, WITHDRAWAL_OF_30);
    return () -> {
      allReady.countDown();
      allReady.await();
      return new WithdrawalAttempt(
          catchThrowable(() -> registerTransaction.register(withdrawalOf30)));
    };
  }

  private static List<BigDecimal> balancesAfterEachApprovedWithdrawal() {
    return Stream.iterate(
            JOSE_LEMA_CHECKING_INITIAL_BALANCE.add(WITHDRAWAL_OF_30),
            balance -> balance.add(WITHDRAWAL_OF_30))
        .limit(EXPECTED_APPROVED_WITHDRAWALS)
        .toList();
  }

  private void openAccountOfActiveCustomer(
      String holderName, String accountNumber, AccountType type, BigDecimal initialBalance) {
    openAccount.open(
        new OpenAccountCommand(
            accountNumber, type, initialBalance, activeCustomerNamed(holderName)));
  }

  private UUID activeCustomerNamed(String name) {
    UUID customerId = UUID.randomUUID();
    synchronizeCustomer.synchronize(
        new CustomerRevision(customerId, CREATED_VERSION, name, ACTIVE, UUID.randomUUID()));
    return customerId;
  }

  private List<StoredMovement> movementsOf(String accountNumber) {
    return jdbcClient
        .sql(MOVEMENTS_OF_ACCOUNT_SQL)
        .param(accountNumber)
        .query((row, rowNumber) ->
            new StoredMovement(
                row.getObject(TRANSACTION_ID_COLUMN, UUID.class),
                TransactionType.valueOf(row.getString(TYPE_COLUMN)),
                row.getBigDecimal(AMOUNT_COLUMN),
                row.getBigDecimal(BALANCE_AFTER_COLUMN),
                TransactionStatus.valueOf(row.getString(STATUS_COLUMN)),
                row.getObject(REVERSED_TRANSACTION_ID_COLUMN, UUID.class)))
        .list();
  }

  private BigDecimal availableBalanceOf(String accountNumber) {
    return jdbcClient
        .sql(AVAILABLE_BALANCE_SQL)
        .param(accountNumber)
        .query(BigDecimal.class)
        .single();
  }

  private static void assertMovement(
      StoredMovement movement,
      TransactionType type,
      BigDecimal amount,
      BigDecimal balanceAfter,
      TransactionStatus status) {
    assertThat(movement)
        .extracting(StoredMovement::type, StoredMovement::status)
        .containsExactly(type, status);
    assertThat(movement.amount()).isEqualByComparingTo(amount);
    assertThat(movement.balanceAfter()).isEqualByComparingTo(balanceAfter);
  }

  private record WithdrawalAttempt(Throwable failure) {

    boolean approved() {
      return failure == null;
    }

    boolean rejected() {
      return failure != null;
    }
  }

  private record StoredMovement(
      UUID transactionId,
      TransactionType type,
      BigDecimal amount,
      BigDecimal balanceAfter,
      TransactionStatus status,
      UUID reversedTransactionId) {}
}
