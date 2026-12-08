package com.samuelcuti.corebanking.account.infrastructure.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import com.samuelcuti.corebanking.account.PostgresTestcontainersConfiguration;
import com.samuelcuti.corebanking.account.application.port.out.AccountRepository;
import com.samuelcuti.corebanking.account.application.port.out.TransactionRepository;
import com.samuelcuti.corebanking.account.domain.model.Account;
import com.samuelcuti.corebanking.account.domain.model.AccountType;
import com.samuelcuti.corebanking.account.domain.model.Transaction;
import com.samuelcuti.corebanking.account.domain.model.TransactionStatus;
import com.samuelcuti.corebanking.account.domain.model.TransactionType;
import jakarta.persistence.PersistenceException;
import jakarta.persistence.Query;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.hibernate.Session;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=validate")
@Import({
  PostgresTestcontainersConfiguration.class,
  AccountPersistenceAdapter.class,
  AccountStatementPersistenceAdapter.class,
  CustomerSnapshotPersistenceAdapter.class,
  TransactionPersistenceAdapter.class
})
class TransactionPersistenceAdapterTest {

  private static final UUID JOSE_LEMA_ID = UUID.fromString("9a3e5c1b-7d2f-4b8a-a6e4-2c1f0d9b7e35");
  private static final UUID MARIANELA_MONTALVO_ID =
      UUID.fromString("5c2d8e4f-1a3b-4c6d-9e8f-7a1b2c3d4e5f");
  private static final UUID JUAN_OSORIO_ID =
      UUID.fromString("8f1c3a7e-2b9d-4e6f-a1c5-7d3b9e2f4a68");
  private static final UUID UNKNOWN_TRANSACTION_ID =
      UUID.fromString("3b7e9f2a-6c4d-4e1f-8a5b-0d9c2e7f1a43");
  private static final String JOSE_LEMA_SAVINGS_NUMBER = "478758";
  private static final String MARIANELA_MONTALVO_CHECKING_NUMBER = "225487";
  private static final String JUAN_OSORIO_SAVINGS_NUMBER = "495878";
  private static final BigDecimal JOSE_LEMA_INITIAL_BALANCE = new BigDecimal("2000");
  private static final BigDecimal MARIANELA_MONTALVO_INITIAL_BALANCE = new BigDecimal("100");
  private static final BigDecimal WITHDRAWAL_OF_575 = new BigDecimal("-575");
  private static final BigDecimal COMPENSATION_OF_575_WITHDRAWAL = new BigDecimal("575");
  private static final BigDecimal DEPOSIT_OF_150 = new BigDecimal("150");
  private static final BigDecimal WITHDRAWAL_OF_540 = new BigDecimal("-540");
  private static final BigDecimal DEPOSIT_OF_600 = new BigDecimal("600");
  private static final BigDecimal JOSE_LEMA_BALANCE_AFTER_575_WITHDRAWAL = new BigDecimal("1425");
  private static final int MONEY_SCALE = 2;
  private static final Instant MARIANELA_MONTALVO_DEPOSIT_TIME =
      Instant.parse("2026-02-09T09:15:30.654321Z");
  private static final Instant FIRST_JOSE_LEMA_MOVEMENT_TIME =
      Instant.parse("2026-02-10T14:30:15.123456Z");
  private static final Instant SECOND_JOSE_LEMA_MOVEMENT_TIME =
      Instant.parse("2026-02-11T10:05:42.000123Z");
  private static final Instant THIRD_JOSE_LEMA_MOVEMENT_TIME =
      Instant.parse("2026-02-12T16:45:09.999999Z");
  private static final String OCCURRED_AT_PROPERTY = "occurredAt";
  private static final String ACCOUNT_ATTRIBUTE = "account";
  private static final int FIRST_PAGE = 0;
  private static final int TWO_PER_PAGE = 2;
  private static final int THREE_PER_PAGE = 3;
  private static final long JOSE_LEMA_MOVEMENTS = 3L;
  private static final long ALL_MOVEMENTS = 4L;
  private static final int TWO_PAGES = 2;
  private static final long SINGLE_ROW = 1L;
  private static final String TRANSACTION_ID_PARAMETER = "transactionId";
  private static final String REVERSAL_ID_PARAMETER = "reversalId";
  private static final String ORIGINAL_ID_PARAMETER = "originalId";
  private static final String COUNT_REVERSAL_LINKS =
      "SELECT COUNT(*) FROM account_transaction reversal"
          + " JOIN account_transaction original ON reversal.reversal_of = original.id"
          + " WHERE reversal.transaction_id = :reversalId"
          + " AND original.transaction_id = :originalId";
  private static final String DUPLICATE_REVERSAL =
      "INSERT INTO account_transaction (transaction_id, account_id, type, amount,"
          + " balance_after, occurred_at, status, reversal_of)"
          + " SELECT gen_random_uuid(), account_id, type, amount, balance_after, occurred_at,"
          + " status, reversal_of FROM account_transaction WHERE transaction_id = :transactionId";
  private static final String UPDATE_BOOKED_TRANSACTION = "UPDATE account_transaction SET ";
  private static final String OF_BOOKED_TRANSACTION = " WHERE transaction_id = :transactionId";
  private static final String SET_UNKNOWN_TYPE =
      UPDATE_BOOKED_TRANSACTION + "type = 'TRANSFER'" + OF_BOOKED_TRANSACTION;
  private static final String SET_UNKNOWN_STATUS =
      UPDATE_BOOKED_TRANSACTION + "status = 'PENDING'" + OF_BOOKED_TRANSACTION;
  private static final String SET_DEPOSIT_TYPE =
      UPDATE_BOOKED_TRANSACTION + "type = 'DEPOSIT'" + OF_BOOKED_TRANSACTION;
  private static final String NEGATE_AMOUNT =
      UPDATE_BOOKED_TRANSACTION + "amount = -amount" + OF_BOOKED_TRANSACTION;
  private static final String SET_ZERO_AMOUNT_REVERSAL =
      UPDATE_BOOKED_TRANSACTION
          + "type = 'REVERSAL', amount = 0, reversal_of = id"
          + OF_BOOKED_TRANSACTION;
  private static final String NEGATE_BALANCE_AFTER =
      UPDATE_BOOKED_TRANSACTION + "balance_after = -balance_after" + OF_BOOKED_TRANSACTION;
  private static final String SET_REVERSAL_TYPE =
      UPDATE_BOOKED_TRANSACTION + "type = 'REVERSAL'" + OF_BOOKED_TRANSACTION;
  private static final String LINK_DEPOSIT_TO_ITSELF =
      UPDATE_BOOKED_TRANSACTION
          + "type = 'DEPOSIT', amount = -amount, reversal_of = id"
          + OF_BOOKED_TRANSACTION;
  private static final String TYPE_CHECK = "ck_account_transaction_type";
  private static final String AMOUNT_SIGN_CHECK = "ck_account_transaction_amount_sign";
  private static final String STATUS_CHECK = "ck_account_transaction_status";
  private static final String BALANCE_AFTER_CHECK = "ck_account_transaction_balance_after";
  private static final String REVERSAL_LINK_CHECK = "ck_account_transaction_reversal_link";
  private static final String UNIQUE_REVERSAL_OF_CONSTRAINT = "uk_account_transaction_reversal_of";

  private final TransactionRepository transactions;
  private final AccountRepository accounts;
  private final TestEntityManager entityManager;

  @Autowired
  TransactionPersistenceAdapterTest(
      TransactionRepository transactions,
      AccountRepository accounts,
      TestEntityManager entityManager) {
    this.transactions = transactions;
    this.accounts = accounts;
    this.entityManager = entityManager;
  }

  @Test
  void savedWithdrawalIsReadBackWithEveryFieldAndMovesTheAccountBalance() {
    Account joseLema = accounts.save(joseLemaSavings());

    Transaction saved =
        transactions.save(joseLema.apply(WITHDRAWAL_OF_575, FIRST_JOSE_LEMA_MOVEMENT_TIME));
    flushAndClear();

    Transaction found = transactions.findByTransactionId(saved.transactionId()).orElseThrow();
    Account reloadedAccount = accounts.findByAccountNumber(JOSE_LEMA_SAVINGS_NUMBER).orElseThrow();
    assertThat(found)
        .extracting(
            Transaction::transactionId,
            Transaction::accountNumber,
            Transaction::type,
            Transaction::occurredAt,
            Transaction::status)
        .containsExactly(
            saved.transactionId(),
            JOSE_LEMA_SAVINGS_NUMBER,
            TransactionType.WITHDRAWAL,
            FIRST_JOSE_LEMA_MOVEMENT_TIME,
            TransactionStatus.POSTED);
    assertThat(found.amount()).isEqualByComparingTo(WITHDRAWAL_OF_575).hasScaleOf(MONEY_SCALE);
    assertThat(found.balanceAfter())
        .isEqualByComparingTo(JOSE_LEMA_BALANCE_AFTER_575_WITHDRAWAL)
        .hasScaleOf(MONEY_SCALE);
    assertThat(reloadedAccount.availableBalance())
        .isEqualByComparingTo(JOSE_LEMA_BALANCE_AFTER_575_WITHDRAWAL)
        .hasScaleOf(MONEY_SCALE);
  }

  @Test
  void reversalMarksTheOriginalAsReversedAndLinksTheCompensatingRow() {
    Account joseLema = accounts.save(joseLemaSavings());
    Transaction withdrawal =
        transactions.save(joseLema.apply(WITHDRAWAL_OF_575, FIRST_JOSE_LEMA_MOVEMENT_TIME));

    Transaction reversal =
        transactions.save(joseLema.reverse(withdrawal, SECOND_JOSE_LEMA_MOVEMENT_TIME));
    flushAndClear();

    Transaction reloadedWithdrawal =
        transactions.findByTransactionId(withdrawal.transactionId()).orElseThrow();
    Transaction reloadedReversal =
        transactions.findByTransactionId(reversal.transactionId()).orElseThrow();
    Object reversalLinks =
        nativeQuery(COUNT_REVERSAL_LINKS)
            .setParameter(REVERSAL_ID_PARAMETER, reversal.transactionId())
            .setParameter(ORIGINAL_ID_PARAMETER, withdrawal.transactionId())
            .getSingleResult();
    Account reloadedAccount = accounts.findByAccountNumber(JOSE_LEMA_SAVINGS_NUMBER).orElseThrow();
    assertThat(reloadedWithdrawal.status()).isEqualTo(TransactionStatus.REVERSED);
    assertThat(reloadedReversal)
        .extracting(Transaction::type, Transaction::status)
        .containsExactly(TransactionType.REVERSAL, TransactionStatus.POSTED);
    assertThat(reloadedReversal.amount()).isEqualByComparingTo(COMPENSATION_OF_575_WITHDRAWAL);
    assertThat(reversalLinks).isEqualTo(SINGLE_ROW);
    assertThat(reloadedAccount.availableBalance()).isEqualByComparingTo(JOSE_LEMA_INITIAL_BALANCE);
  }

  @Test
  void reloadedTransactionIsEqualToTheSavedOneAndSharesItsHashCode() {
    Transaction saved = bookJoseLemaWithdrawalOf575();
    flushAndClear();

    Transaction reloaded = transactions.findByTransactionId(saved.transactionId()).orElseThrow();

    assertThat(reloaded).isNotSameAs(saved).isEqualTo(saved).hasSameHashCodeAs(saved);
  }

  @Test
  void transactionsWithDifferentIdentifiersAreNotEqual() {
    Account joseLema = accounts.save(joseLemaSavings());

    Transaction withdrawal =
        transactions.save(joseLema.apply(WITHDRAWAL_OF_575, FIRST_JOSE_LEMA_MOVEMENT_TIME));
    Transaction deposit =
        transactions.save(joseLema.apply(DEPOSIT_OF_150, SECOND_JOSE_LEMA_MOVEMENT_TIME));

    assertThat(withdrawal).isNotEqualTo(deposit);
  }

  @Test
  void findAccountNumberOfReturnsTheNumberWithoutManagingAnyEntity() {
    Transaction withdrawal = bookJoseLemaWithdrawalOf575();
    flushAndClear();

    Optional<String> accountNumber = transactions.findAccountNumberOf(withdrawal.transactionId());

    assertThat(accountNumber).contains(JOSE_LEMA_SAVINGS_NUMBER);
    assertThat(managedEntityCount()).isZero();
  }

  @Test
  void findAccountNumberOfReturnsEmptyForUnknownTransaction() {
    bookJoseLemaWithdrawalOf575();

    Optional<String> accountNumber = transactions.findAccountNumberOf(UNKNOWN_TRANSACTION_ID);

    assertThat(accountNumber).isEmpty();
  }

  @Test
  void findByTransactionIdReturnsEmptyForUnknownTransaction() {
    bookJoseLemaWithdrawalOf575();

    Optional<Transaction> found = transactions.findByTransactionId(UNKNOWN_TRANSACTION_ID);

    assertThat(found).isEmpty();
  }

  @Test
  void findByTransactionIdReturnsTransactionWithAccountFetched() {
    Transaction withdrawal = bookJoseLemaWithdrawalOf575();
    flushAndClear();

    Transaction found = transactions.findByTransactionId(withdrawal.transactionId()).orElseThrow();

    assertThat(hasAccountLoaded(found)).isTrue();
  }

  @Test
  void findAllByAccountNumberReturnsOnlyThatAccountPagedByOccurrenceWithAccountFetched() {
    bookMovementsOfBothAccounts();

    Page<Transaction> page =
        transactions.findAllByAccountNumber(
            JOSE_LEMA_SAVINGS_NUMBER,
            PageRequest.of(FIRST_PAGE, TWO_PER_PAGE, Sort.by(OCCURRED_AT_PROPERTY)));

    assertThat(page.getContent())
        .allMatch(this::hasAccountLoaded)
        .extracting(Transaction::occurredAt)
        .containsExactly(FIRST_JOSE_LEMA_MOVEMENT_TIME, SECOND_JOSE_LEMA_MOVEMENT_TIME);
    assertThat(page.getTotalElements()).isEqualTo(JOSE_LEMA_MOVEMENTS);
    assertThat(page.getTotalPages()).isEqualTo(TWO_PAGES);
  }

  @Test
  void findAllReturnsMovementsOfEveryAccountWithAccountFetched() {
    bookMovementsOfBothAccounts();

    Page<Transaction> page =
        transactions.findAll(
            PageRequest.of(FIRST_PAGE, THREE_PER_PAGE, Sort.by(OCCURRED_AT_PROPERTY)));

    assertThat(page.getContent())
        .allMatch(this::hasAccountLoaded)
        .extracting(Transaction::accountNumber)
        .containsExactly(
            MARIANELA_MONTALVO_CHECKING_NUMBER, JOSE_LEMA_SAVINGS_NUMBER, JOSE_LEMA_SAVINGS_NUMBER);
    assertThat(page.getTotalElements()).isEqualTo(ALL_MOVEMENTS);
  }

  @Test
  void existsByAccountNumberIsFalseBeforeTheFirstMovement() {
    accounts.save(joseLemaSavings());

    boolean hasMovements = transactions.existsByAccountNumber(JOSE_LEMA_SAVINGS_NUMBER);

    assertThat(hasMovements).isFalse();
  }

  @Test
  void existsByAccountNumberIsTrueOnlyForTheAccountWithMovements() {
    bookJoseLemaWithdrawalOf575();
    accounts.save(juanOsorioSavings());

    boolean joseLemaHasMovements = transactions.existsByAccountNumber(JOSE_LEMA_SAVINGS_NUMBER);
    boolean juanOsorioHasMovements = transactions.existsByAccountNumber(JUAN_OSORIO_SAVINGS_NUMBER);

    assertThat(joseLemaHasMovements).isTrue();
    assertThat(juanOsorioHasMovements).isFalse();
  }

  @ParameterizedTest
  @EnumSource(InvalidTransactionRow.class)
  void checkConstraintsRejectRowsWrittenBypassingTheEntity(InvalidTransactionRow invalidRow) {
    Transaction withdrawal = bookJoseLemaWithdrawalOf575();
    entityManager.flush();
    Query invalidUpdate =
        nativeQuery(invalidRow.update())
            .setParameter(TRANSACTION_ID_PARAMETER, withdrawal.transactionId());

    Throwable thrown = catchThrowable(invalidUpdate::executeUpdate);

    assertThat(thrown)
        .isInstanceOf(PersistenceException.class)
        .rootCause()
        .isInstanceOf(SQLException.class)
        .hasMessageContaining(invalidRow.violatedConstraint());
  }

  @Test
  void secondReversalOfTheSameTransactionViolatesUniqueReversalOf() {
    Account joseLema = accounts.save(joseLemaSavings());
    Transaction withdrawal =
        transactions.save(joseLema.apply(WITHDRAWAL_OF_575, FIRST_JOSE_LEMA_MOVEMENT_TIME));
    Transaction reversal =
        transactions.save(joseLema.reverse(withdrawal, SECOND_JOSE_LEMA_MOVEMENT_TIME));
    entityManager.flush();
    Query duplicateReversal =
        nativeQuery(DUPLICATE_REVERSAL)
            .setParameter(TRANSACTION_ID_PARAMETER, reversal.transactionId());

    Throwable thrown = catchThrowable(duplicateReversal::executeUpdate);

    assertThat(thrown)
        .isInstanceOf(PersistenceException.class)
        .rootCause()
        .isInstanceOf(SQLException.class)
        .hasMessageContaining(UNIQUE_REVERSAL_OF_CONSTRAINT);
  }

  enum InvalidTransactionRow {
    UNKNOWN_TYPE(SET_UNKNOWN_TYPE, TYPE_CHECK),
    UNKNOWN_STATUS(SET_UNKNOWN_STATUS, STATUS_CHECK),
    DEPOSIT_WITH_NEGATIVE_AMOUNT(SET_DEPOSIT_TYPE, AMOUNT_SIGN_CHECK),
    WITHDRAWAL_WITH_POSITIVE_AMOUNT(NEGATE_AMOUNT, AMOUNT_SIGN_CHECK),
    REVERSAL_WITH_ZERO_AMOUNT(SET_ZERO_AMOUNT_REVERSAL, AMOUNT_SIGN_CHECK),
    NEGATIVE_BALANCE_AFTER(NEGATE_BALANCE_AFTER, BALANCE_AFTER_CHECK),
    REVERSAL_WITHOUT_ORIGINAL(SET_REVERSAL_TYPE, REVERSAL_LINK_CHECK),
    DEPOSIT_LINKED_TO_ORIGINAL(LINK_DEPOSIT_TO_ITSELF, REVERSAL_LINK_CHECK);

    private final String update;
    private final String violatedConstraint;

    InvalidTransactionRow(String update, String violatedConstraint) {
      this.update = update;
      this.violatedConstraint = violatedConstraint;
    }

    String update() {
      return update;
    }

    String violatedConstraint() {
      return violatedConstraint;
    }
  }

  private Transaction bookJoseLemaWithdrawalOf575() {
    Account joseLema = accounts.save(joseLemaSavings());
    return transactions.save(joseLema.apply(WITHDRAWAL_OF_575, FIRST_JOSE_LEMA_MOVEMENT_TIME));
  }

  private void bookMovementsOfBothAccounts() {
    Account joseLema = accounts.save(joseLemaSavings());
    Account marianela = accounts.save(marianelaMontalvoChecking());
    transactions.save(joseLema.apply(DEPOSIT_OF_150, SECOND_JOSE_LEMA_MOVEMENT_TIME));
    transactions.save(joseLema.apply(WITHDRAWAL_OF_575, FIRST_JOSE_LEMA_MOVEMENT_TIME));
    transactions.save(joseLema.apply(WITHDRAWAL_OF_540, THIRD_JOSE_LEMA_MOVEMENT_TIME));
    transactions.save(marianela.apply(DEPOSIT_OF_600, MARIANELA_MONTALVO_DEPOSIT_TIME));
    flushAndClear();
  }

  private void flushAndClear() {
    entityManager.flush();
    entityManager.clear();
  }

  private Query nativeQuery(String sql) {
    return entityManager.getEntityManager().createNativeQuery(sql);
  }

  private boolean hasAccountLoaded(Transaction transaction) {
    return entityManager
        .getEntityManager()
        .getEntityManagerFactory()
        .getPersistenceUnitUtil()
        .isLoaded(transaction, ACCOUNT_ATTRIBUTE);
  }

  private int managedEntityCount() {
    return entityManager.getEntityManager().unwrap(Session.class).getStatistics().getEntityCount();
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

  private static Account juanOsorioSavings() {
    return Account.open(
        JUAN_OSORIO_SAVINGS_NUMBER, AccountType.SAVINGS, BigDecimal.ZERO, JUAN_OSORIO_ID);
  }
}
