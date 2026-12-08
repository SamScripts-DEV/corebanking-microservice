package com.samuelcuti.corebanking.account.infrastructure.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.assertj.core.api.InstanceOfAssertFactories.list;

import com.samuelcuti.corebanking.account.PostgresTestcontainersConfiguration;
import com.samuelcuti.corebanking.account.application.port.out.AccountRepository;
import com.samuelcuti.corebanking.account.application.port.out.AccountStatementRepository;
import com.samuelcuti.corebanking.account.application.port.out.StatementAccount;
import com.samuelcuti.corebanking.account.application.port.out.StatementTransaction;
import com.samuelcuti.corebanking.account.application.port.out.TransactionRepository;
import com.samuelcuti.corebanking.account.domain.model.Account;
import com.samuelcuti.corebanking.account.domain.model.AccountType;
import com.samuelcuti.corebanking.account.domain.model.ReportPeriod;
import com.samuelcuti.corebanking.account.domain.model.Transaction;
import com.samuelcuti.corebanking.account.domain.model.TransactionStatus;
import com.samuelcuti.corebanking.account.domain.model.TransactionType;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import org.assertj.core.api.ListAssert;
import org.hibernate.Session;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;

@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=validate")
@Import({
  PostgresTestcontainersConfiguration.class,
  AccountPersistenceAdapter.class,
  AccountStatementPersistenceAdapter.class,
  CustomerSnapshotPersistenceAdapter.class,
  TransactionPersistenceAdapter.class
})
class AccountStatementPersistenceAdapterTest {

  private static final UUID JOSE_LEMA_ID = UUID.fromString("9a3e5c1b-7d2f-4b8a-a6e4-2c1f0d9b7e35");
  private static final UUID MARIANELA_MONTALVO_ID =
      UUID.fromString("5c2d8e4f-1a3b-4c6d-9e8f-7a1b2c3d4e5f");
  private static final UUID JUAN_OSORIO_ID =
      UUID.fromString("8f1c3a7e-2b9d-4e6f-a1c5-7d3b9e2f4a68");
  private static final String JOSE_LEMA_SAVINGS_NUMBER = "478758";
  private static final String MARIANELA_MONTALVO_CHECKING_NUMBER = "225487";
  private static final String MARIANELA_MONTALVO_SAVINGS_NUMBER = "496825";
  private static final String MARIANELA_MONTALVO_SEVEN_DIGIT_NUMBER = "1000000";
  private static final int FIRST_GENERATED_ACCOUNT_NUMBER = 600000;
  private static final BigDecimal JOSE_LEMA_INITIAL_BALANCE = new BigDecimal("2000");
  private static final BigDecimal MARIANELA_MONTALVO_CHECKING_INITIAL_BALANCE =
      new BigDecimal("100");
  private static final BigDecimal MARIANELA_MONTALVO_SAVINGS_INITIAL_BALANCE =
      new BigDecimal("540");
  private static final BigDecimal DEPOSIT_OF_600 = new BigDecimal("600");
  private static final BigDecimal DEPOSIT_OF_150 = new BigDecimal("150");
  private static final BigDecimal WITHDRAWAL_OF_540 = new BigDecimal("-540");
  private static final BigDecimal WITHDRAWAL_OF_575 = new BigDecimal("-575");
  private static final BigDecimal BALANCE_AFTER_600_DEPOSIT = new BigDecimal("700");
  private static final BigDecimal BALANCE_AFTER_CORRECTED_DEPOSIT = new BigDecimal("250");
  private static final LocalDate PERIOD_FROM = LocalDate.parse("2022-02-01");
  private static final LocalDate PERIOD_TO = LocalDate.parse("2022-02-10");
  private static final ReportPeriod DOCUMENT_PERIOD = new ReportPeriod(PERIOD_FROM, PERIOD_TO);
  private static final Instant MICROSECOND_BEFORE_PERIOD =
      Instant.parse("2022-02-01T04:59:59.999999Z");
  private static final Instant PERIOD_START = Instant.parse("2022-02-01T05:00:00Z");
  private static final Instant PERIOD_LAST_MICROSECOND =
      Instant.parse("2022-02-11T04:59:59.999999Z");
  private static final Instant PERIOD_END = Instant.parse("2022-02-11T05:00:00Z");
  private static final Instant MARIANELA_MONTALVO_DEPOSIT_TIME =
      Instant.parse("2022-02-11T01:00:00Z");
  private static final Instant MARIANELA_MONTALVO_WITHDRAWAL_TIME =
      Instant.parse("2022-02-08T15:30:00Z");
  private static final Instant JOSE_LEMA_WITHDRAWAL_TIME = Instant.parse("2022-02-09T14:00:00Z");
  private static final Instant WITHDRAWAL_BEFORE_PERIOD_TIME =
      Instant.parse("2022-01-15T16:00:00Z");
  private static final Instant ORIGINAL_DEPOSIT_TIME = Instant.parse("2022-02-09T13:10:00Z");
  private static final Instant CORRECTION_TIME = Instant.parse("2022-02-10T16:20:00Z");
  private static final Instant SIMULTANEOUS_DEPOSITS_TIME = Instant.parse("2022-02-07T13:45:00Z");
  private static final long LOWER_ROW_ID = 900_000_001L;
  private static final long HIGHER_ROW_ID = 900_000_002L;
  private static final String INSERT_DEPOSIT_WITH_ROW_ID =
      "INSERT INTO account_transaction (id, transaction_id, account_id, type, amount,"
          + " balance_after, occurred_at, status) OVERRIDING SYSTEM VALUE VALUES (:rowId,"
          + " gen_random_uuid(), (SELECT id FROM account WHERE account_number = :accountNumber),"
          + " 'DEPOSIT', :amount, :balanceAfter, :occurredAt, 'POSTED')";
  private static final String ROW_ID_PARAMETER = "rowId";
  private static final String ACCOUNT_NUMBER_PARAMETER = "accountNumber";
  private static final String AMOUNT_PARAMETER = "amount";
  private static final String BALANCE_AFTER_PARAMETER = "balanceAfter";
  private static final String OCCURRED_AT_PARAMETER = "occurredAt";
  private static final int ONE_ACCOUNT = 1;
  private static final int THREE_ACCOUNTS = 3;
  private static final int TEN_ACCOUNTS = 10;
  private static final int SINGLE_MOVEMENT = 1;
  private static final int NO_MOVEMENTS = 0;
  private static final long ACCOUNTS_QUERY_ONLY = 1L;
  private static final long ACCOUNTS_AND_TRANSACTIONS_QUERIES = 2L;

  private final AccountStatementRepository statements;
  private final AccountRepository accounts;
  private final TransactionRepository transactions;
  private final TestEntityManager entityManager;

  @Autowired
  AccountStatementPersistenceAdapterTest(
      AccountStatementRepository statements,
      AccountRepository accounts,
      TransactionRepository transactions,
      TestEntityManager entityManager) {
    this.statements = statements;
    this.accounts = accounts;
    this.transactions = transactions;
    this.entityManager = entityManager;
  }

  @AfterEach
  void stopCountingStatements() {
    statistics().setStatisticsEnabled(false);
  }

  @Test
  void marianelaMontalvoStatementMatchesTheDocument() {
    Account checking = accounts.save(marianelaMontalvoChecking());
    Account savings = accounts.save(marianelaMontalvoSavings());
    Transaction deposit =
        transactions.save(checking.apply(DEPOSIT_OF_600, MARIANELA_MONTALVO_DEPOSIT_TIME));
    Transaction withdrawal =
        transactions.save(savings.apply(WITHDRAWAL_OF_540, MARIANELA_MONTALVO_WITHDRAWAL_TIME));
    flushAndClear();

    List<StatementAccount> statement =
        statements.findAccountsOf(MARIANELA_MONTALVO_ID, DOCUMENT_PERIOD);

    assertThat(statement)
        .usingRecursiveComparison()
        .withComparatorForType(BigDecimal::compareTo, BigDecimal.class)
        .isEqualTo(
            List.of(
                new StatementAccount(
                    MARIANELA_MONTALVO_CHECKING_NUMBER,
                    AccountType.CHECKING,
                    MARIANELA_MONTALVO_CHECKING_INITIAL_BALANCE,
                    BALANCE_AFTER_600_DEPOSIT,
                    true,
                    List.of(
                        new StatementTransaction(
                            deposit.transactionId(),
                            TransactionType.DEPOSIT,
                            DEPOSIT_OF_600,
                            BALANCE_AFTER_600_DEPOSIT,
                            MARIANELA_MONTALVO_DEPOSIT_TIME,
                            TransactionStatus.POSTED))),
                new StatementAccount(
                    MARIANELA_MONTALVO_SAVINGS_NUMBER,
                    AccountType.SAVINGS,
                    MARIANELA_MONTALVO_SAVINGS_INITIAL_BALANCE,
                    BigDecimal.ZERO,
                    true,
                    List.of(
                        new StatementTransaction(
                            withdrawal.transactionId(),
                            TransactionType.WITHDRAWAL,
                            WITHDRAWAL_OF_540,
                            BigDecimal.ZERO,
                            MARIANELA_MONTALVO_WITHDRAWAL_TIME,
                            TransactionStatus.POSTED)))));
  }

  @Test
  void accountsAreOrderedByTheNumericValueOfTheirNumber() {
    accounts.save(marianelaMontalvoSavingsNumbered(MARIANELA_MONTALVO_SEVEN_DIGIT_NUMBER));
    accounts.save(marianelaMontalvoSavings());
    accounts.save(marianelaMontalvoChecking());
    flushAndClear();

    List<StatementAccount> statement =
        statements.findAccountsOf(MARIANELA_MONTALVO_ID, DOCUMENT_PERIOD);

    assertThat(statement)
        .extracting(StatementAccount::accountNumber)
        .containsExactly(
            MARIANELA_MONTALVO_CHECKING_NUMBER,
            MARIANELA_MONTALVO_SAVINGS_NUMBER,
            MARIANELA_MONTALVO_SEVEN_DIGIT_NUMBER);
  }

  @Test
  void periodKeepsItsFirstAndLastMicrosecondInGuayaquilAndLeavesOutTheirNeighbours() {
    Account checking = accounts.save(marianelaMontalvoChecking());
    transactions.save(checking.apply(DEPOSIT_OF_600, MICROSECOND_BEFORE_PERIOD));
    transactions.save(checking.apply(DEPOSIT_OF_600, PERIOD_START));
    transactions.save(checking.apply(DEPOSIT_OF_600, PERIOD_LAST_MICROSECOND));
    transactions.save(checking.apply(DEPOSIT_OF_600, PERIOD_END));
    flushAndClear();

    List<StatementAccount> statement =
        statements.findAccountsOf(MARIANELA_MONTALVO_ID, DOCUMENT_PERIOD);

    assertThatTransactionsOfSingleAccount(statement)
        .extracting(StatementTransaction::occurredAt)
        .containsExactly(PERIOD_START, PERIOD_LAST_MICROSECOND);
  }

  @Test
  void correctionShowsReversedOriginalThenReversalAndReplacementSharingTheirInstant() {
    Account checking = accounts.save(marianelaMontalvoChecking());
    Transaction original = transactions.save(checking.apply(DEPOSIT_OF_600, ORIGINAL_DEPOSIT_TIME));
    Transaction reversal = transactions.save(checking.reverse(original, CORRECTION_TIME));
    Transaction replacement = transactions.save(checking.apply(DEPOSIT_OF_150, CORRECTION_TIME));
    flushAndClear();

    List<StatementAccount> statement =
        statements.findAccountsOf(MARIANELA_MONTALVO_ID, DOCUMENT_PERIOD);

    assertThatTransactionsOfSingleAccount(statement)
        .extracting(
            StatementTransaction::transactionId,
            StatementTransaction::type,
            StatementTransaction::status,
            StatementTransaction::occurredAt)
        .containsExactly(
            tuple(
                original.transactionId(),
                TransactionType.DEPOSIT,
                TransactionStatus.REVERSED,
                ORIGINAL_DEPOSIT_TIME),
            tuple(
                reversal.transactionId(),
                TransactionType.REVERSAL,
                TransactionStatus.POSTED,
                CORRECTION_TIME),
            tuple(
                replacement.transactionId(),
                TransactionType.DEPOSIT,
                TransactionStatus.POSTED,
                CORRECTION_TIME));
    assertThatTransactionsOfSingleAccount(statement)
        .extracting(StatementTransaction::balanceAfter)
        .usingElementComparator(BigDecimal::compareTo)
        .containsExactly(
            BALANCE_AFTER_600_DEPOSIT,
            MARIANELA_MONTALVO_CHECKING_INITIAL_BALANCE,
            BALANCE_AFTER_CORRECTED_DEPOSIT);
  }

  @Test
  void movementsSharingAnInstantComeOutByRowIdEvenWhenStoredInReverseOrder() {
    accounts.save(marianelaMontalvoChecking());
    insertSimultaneousDeposit(HIGHER_ROW_ID, DEPOSIT_OF_150);
    insertSimultaneousDeposit(LOWER_ROW_ID, DEPOSIT_OF_600);
    flushAndClear();

    List<StatementAccount> statement =
        statements.findAccountsOf(MARIANELA_MONTALVO_ID, DOCUMENT_PERIOD);

    assertThatTransactionsOfSingleAccount(statement)
        .extracting(StatementTransaction::amount)
        .usingElementComparator(BigDecimal::compareTo)
        .containsExactly(DEPOSIT_OF_600, DEPOSIT_OF_150);
  }

  @Test
  void accountWithoutMovementsInThePeriodComesWithNoTransactions() {
    Account checking = accounts.save(marianelaMontalvoChecking());
    Account savings = accounts.save(marianelaMontalvoSavings());
    transactions.save(checking.apply(DEPOSIT_OF_600, MARIANELA_MONTALVO_DEPOSIT_TIME));
    transactions.save(savings.apply(WITHDRAWAL_OF_540, WITHDRAWAL_BEFORE_PERIOD_TIME));
    flushAndClear();

    List<StatementAccount> statement =
        statements.findAccountsOf(MARIANELA_MONTALVO_ID, DOCUMENT_PERIOD);

    assertThat(statement)
        .extracting(StatementAccount::accountNumber, account -> account.transactions().size())
        .containsExactly(
            tuple(MARIANELA_MONTALVO_CHECKING_NUMBER, SINGLE_MOVEMENT),
            tuple(MARIANELA_MONTALVO_SAVINGS_NUMBER, NO_MOVEMENTS));
    assertThat(statement.getLast().availableBalance()).isEqualByComparingTo(BigDecimal.ZERO);
  }

  @Test
  void accountsAndMovementsOfOtherCustomersAreLeftOut() {
    Account joseLema = accounts.save(joseLemaSavings());
    Account checking = accounts.save(marianelaMontalvoChecking());
    transactions.save(joseLema.apply(WITHDRAWAL_OF_575, JOSE_LEMA_WITHDRAWAL_TIME));
    Transaction deposit =
        transactions.save(checking.apply(DEPOSIT_OF_600, MARIANELA_MONTALVO_DEPOSIT_TIME));
    flushAndClear();

    List<StatementAccount> statement =
        statements.findAccountsOf(MARIANELA_MONTALVO_ID, DOCUMENT_PERIOD);

    assertThat(statement)
        .extracting(StatementAccount::accountNumber)
        .containsExactly(MARIANELA_MONTALVO_CHECKING_NUMBER);
    assertThatTransactionsOfSingleAccount(statement)
        .extracting(StatementTransaction::transactionId)
        .containsExactly(deposit.transactionId());
  }

  @Test
  void customerWithoutAccountsGetsAnEmptyStatementFromASingleQuery() {
    accounts.save(joseLemaSavings());
    Statistics statistics = startCountingStatements();

    List<StatementAccount> statement = statements.findAccountsOf(JUAN_OSORIO_ID, DOCUMENT_PERIOD);

    assertThat(statement).isEmpty();
    assertThat(statistics.getPrepareStatementCount()).isEqualTo(ACCOUNTS_QUERY_ONLY);
  }

  @ParameterizedTest
  @ValueSource(ints = {ONE_ACCOUNT, THREE_ACCOUNTS, TEN_ACCOUNTS})
  void statementTakesTwoQueriesWhateverTheNumberOfAccounts(int accountCount) {
    openMarianelaMontalvoAccountsWithOneDepositEach(accountCount);
    Statistics statistics = startCountingStatements();

    List<StatementAccount> statement =
        statements.findAccountsOf(MARIANELA_MONTALVO_ID, DOCUMENT_PERIOD);

    assertThat(statement)
        .hasSize(accountCount)
        .allSatisfy(account -> assertThat(account.transactions()).hasSize(SINGLE_MOVEMENT));
    assertThat(statistics.getPrepareStatementCount()).isEqualTo(ACCOUNTS_AND_TRANSACTIONS_QUERIES);
  }

  @Test
  void statementLeavesNoEntityManaged() {
    Account checking = accounts.save(marianelaMontalvoChecking());
    transactions.save(checking.apply(DEPOSIT_OF_600, MARIANELA_MONTALVO_DEPOSIT_TIME));
    flushAndClear();

    List<StatementAccount> statement =
        statements.findAccountsOf(MARIANELA_MONTALVO_ID, DOCUMENT_PERIOD);

    assertThat(statement).isNotEmpty();
    assertThat(managedEntityCount()).isZero();
  }

  private void openMarianelaMontalvoAccountsWithOneDepositEach(int accountCount) {
    IntStream.range(0, accountCount)
        .forEach(offset -> {
          Account account =
              accounts.save(
                  marianelaMontalvoSavingsNumbered(
                      String.valueOf(FIRST_GENERATED_ACCOUNT_NUMBER + offset)));
          transactions.save(account.apply(DEPOSIT_OF_600, MARIANELA_MONTALVO_DEPOSIT_TIME));
        });
  }

  private void insertSimultaneousDeposit(long rowId, BigDecimal amount) {
    entityManager
        .getEntityManager()
        .createNativeQuery(INSERT_DEPOSIT_WITH_ROW_ID)
        .setParameter(ROW_ID_PARAMETER, rowId)
        .setParameter(ACCOUNT_NUMBER_PARAMETER, MARIANELA_MONTALVO_CHECKING_NUMBER)
        .setParameter(AMOUNT_PARAMETER, amount)
        .setParameter(
            BALANCE_AFTER_PARAMETER, MARIANELA_MONTALVO_CHECKING_INITIAL_BALANCE.add(amount))
        .setParameter(OCCURRED_AT_PARAMETER, SIMULTANEOUS_DEPOSITS_TIME)
        .executeUpdate();
  }

  private Statistics startCountingStatements() {
    flushAndClear();
    Statistics statistics = statistics();
    statistics.setStatisticsEnabled(true);
    statistics.clear();
    return statistics;
  }

  private Statistics statistics() {
    return entityManager
        .getEntityManager()
        .getEntityManagerFactory()
        .unwrap(SessionFactory.class)
        .getStatistics();
  }

  private void flushAndClear() {
    entityManager.flush();
    entityManager.clear();
  }

  private int managedEntityCount() {
    return entityManager.getEntityManager().unwrap(Session.class).getStatistics().getEntityCount();
  }

  private static ListAssert<StatementTransaction> assertThatTransactionsOfSingleAccount(
      List<StatementAccount> statement) {
    return assertThat(statement)
        .singleElement()
        .extracting(StatementAccount::transactions, list(StatementTransaction.class));
  }

  private static Account joseLemaSavings() {
    return Account.open(
        JOSE_LEMA_SAVINGS_NUMBER, AccountType.SAVINGS, JOSE_LEMA_INITIAL_BALANCE, JOSE_LEMA_ID);
  }

  private static Account marianelaMontalvoChecking() {
    return Account.open(
        MARIANELA_MONTALVO_CHECKING_NUMBER,
        AccountType.CHECKING,
        MARIANELA_MONTALVO_CHECKING_INITIAL_BALANCE,
        MARIANELA_MONTALVO_ID);
  }

  private static Account marianelaMontalvoSavings() {
    return Account.open(
        MARIANELA_MONTALVO_SAVINGS_NUMBER,
        AccountType.SAVINGS,
        MARIANELA_MONTALVO_SAVINGS_INITIAL_BALANCE,
        MARIANELA_MONTALVO_ID);
  }

  private static Account marianelaMontalvoSavingsNumbered(String accountNumber) {
    return Account.open(accountNumber, AccountType.SAVINGS, BigDecimal.ZERO, MARIANELA_MONTALVO_ID);
  }
}
