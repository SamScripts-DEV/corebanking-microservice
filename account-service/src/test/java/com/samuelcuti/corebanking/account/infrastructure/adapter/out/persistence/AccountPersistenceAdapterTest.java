package com.samuelcuti.corebanking.account.infrastructure.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import com.samuelcuti.corebanking.account.PostgresTestcontainersConfiguration;
import com.samuelcuti.corebanking.account.application.port.out.AccountRepository;
import com.samuelcuti.corebanking.account.domain.exception.AccountAlreadyExistsException;
import com.samuelcuti.corebanking.account.domain.model.Account;
import com.samuelcuti.corebanking.account.domain.model.AccountType;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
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
class AccountPersistenceAdapterTest {

  private static final UUID JOSE_LEMA_ID = UUID.fromString("9a3e5c1b-7d2f-4b8a-a6e4-2c1f0d9b7e35");
  private static final UUID MARIANELA_MONTALVO_ID =
      UUID.fromString("5c2d8e4f-1a3b-4c6d-9e8f-7a1b2c3d4e5f");
  private static final UUID JUAN_OSORIO_ID =
      UUID.fromString("8f1c3a7e-2b9d-4e6f-a1c5-7d3b9e2f4a68");
  private static final String JOSE_LEMA_SAVINGS_NUMBER = "478758";
  private static final String MARIANELA_MONTALVO_CHECKING_NUMBER = "225487";
  private static final String JUAN_OSORIO_SAVINGS_NUMBER = "495878";
  private static final String UNOPENED_ACCOUNT_NUMBER = "585545";
  private static final String FIVE_DIGITS = "47875";
  private static final BigDecimal JOSE_LEMA_INITIAL_BALANCE = new BigDecimal("2000");
  private static final BigDecimal MARIANELA_MONTALVO_INITIAL_BALANCE = new BigDecimal("100");
  private static final BigDecimal REPLACED_INITIAL_BALANCE = new BigDecimal("1000");
  private static final BigDecimal JOSE_LEMA_BALANCE_AFTER_DEPOSIT = new BigDecimal("2600");
  private static final String SET_AVAILABLE_BALANCE =
      "UPDATE account SET available_balance = :availableBalance"
          + " WHERE account_number = :accountNumber";
  private static final String AVAILABLE_BALANCE_PARAMETER = "availableBalance";
  private static final String ACCOUNT_ALREADY_EXISTS_CODE = "ACCOUNT_ALREADY_EXISTS";
  private static final String ACCOUNT_NUMBER_CHECK_CONSTRAINT = "ck_account_account_number";
  private static final String INSERT_ACCOUNT =
      "INSERT INTO account (account_number, type, initial_balance, available_balance,"
          + " customer_id, active) VALUES (:accountNumber, 'SAVINGS', 0, 0, :customerId, true)";
  private static final String ACCOUNT_NUMBER_PARAMETER = "accountNumber";
  private static final String CUSTOMER_ID_PARAMETER = "customerId";
  private static final String ACCOUNT_NUMBER_PROPERTY = "accountNumber";
  private static final int FIRST_PAGE = 0;
  private static final int PAGE_SIZE = 2;
  private static final long TOTAL_ACCOUNTS = 3L;

  private final AccountRepository accounts;
  private final TestEntityManager entityManager;

  @Autowired
  AccountPersistenceAdapterTest(AccountRepository accounts, TestEntityManager entityManager) {
    this.accounts = accounts;
    this.entityManager = entityManager;
  }

  @Test
  void savedAccountIsReadBackEqualToTheSavedOne() {
    Account saved = accounts.save(joseLemaSavings());
    entityManager.clear();

    Account found = accounts.findByAccountNumber(JOSE_LEMA_SAVINGS_NUMBER).orElseThrow();

    assertThat(found).isNotSameAs(saved).isEqualTo(saved);
    assertThat(found).usingRecursiveComparison().isEqualTo(saved);
  }

  @Test
  void accountsWithDifferentIdentifiersAreNotEqual() {
    Account joseLema = accounts.save(joseLemaSavings());
    Account marianela = accounts.save(marianelaMontalvoChecking());

    assertThat(joseLema).isNotEqualTo(marianela);
  }

  @Test
  void changesOfLockedAccountAreWrittenOnSave() {
    accounts.save(joseLemaSavings());
    entityManager.clear();
    Account locked = accounts.findLockedByAccountNumber(JOSE_LEMA_SAVINGS_NUMBER).orElseThrow();
    locked.changeType(AccountType.CHECKING);
    locked.changeInitialBalance(REPLACED_INITIAL_BALANCE);

    accounts.save(locked);
    entityManager.clear();

    Account reloaded = accounts.findByAccountNumber(JOSE_LEMA_SAVINGS_NUMBER).orElseThrow();
    assertThat(reloaded.type()).isEqualTo(AccountType.CHECKING);
    assertThat(reloaded.initialBalance()).isEqualByComparingTo(REPLACED_INITIAL_BALANCE);
    assertThat(reloaded.availableBalance()).isEqualByComparingTo(REPLACED_INITIAL_BALANCE);
    assertThat(reloaded.customerId()).isEqualTo(JOSE_LEMA_ID);
  }

  @Test
  void unchangedInitialBalanceKeepsAvailableBalanceMovedByTransactions() {
    accounts.save(joseLemaSavings());
    entityManager
        .getEntityManager()
        .createNativeQuery(SET_AVAILABLE_BALANCE)
        .setParameter(AVAILABLE_BALANCE_PARAMETER, JOSE_LEMA_BALANCE_AFTER_DEPOSIT)
        .setParameter(ACCOUNT_NUMBER_PARAMETER, JOSE_LEMA_SAVINGS_NUMBER)
        .executeUpdate();
    entityManager.clear();
    Account locked = accounts.findLockedByAccountNumber(JOSE_LEMA_SAVINGS_NUMBER).orElseThrow();
    locked.changeType(AccountType.CHECKING);
    locked.changeInitialBalance(JOSE_LEMA_INITIAL_BALANCE);

    accounts.save(locked);
    entityManager.clear();

    Account reloaded = accounts.findByAccountNumber(JOSE_LEMA_SAVINGS_NUMBER).orElseThrow();
    assertThat(reloaded.type()).isEqualTo(AccountType.CHECKING);
    assertThat(reloaded.initialBalance()).isEqualByComparingTo(JOSE_LEMA_INITIAL_BALANCE);
    assertThat(reloaded.availableBalance()).isEqualByComparingTo(JOSE_LEMA_BALANCE_AFTER_DEPOSIT);
  }

  @Test
  @ExtendWith(OutputCaptureExtension.class)
  void saveOfDuplicateAccountNumberFailsWithAccountAlreadyExistsWithoutLoggingIt(
      CapturedOutput output) {
    accounts.save(joseLemaSavings());
    Account duplicate =
        Account.open(
            JOSE_LEMA_SAVINGS_NUMBER,
            AccountType.CHECKING,
            MARIANELA_MONTALVO_INITIAL_BALANCE,
            MARIANELA_MONTALVO_ID);

    AccountAlreadyExistsException exception =
        catchThrowableOfType(AccountAlreadyExistsException.class, () -> accounts.save(duplicate));

    assertThat(exception.errorCode()).isEqualTo(ACCOUNT_ALREADY_EXISTS_CODE);
    assertThat(exception.messageArguments()).containsExactly(JOSE_LEMA_SAVINGS_NUMBER);
    assertThat(output.getOut()).doesNotContain(JOSE_LEMA_SAVINGS_NUMBER);
  }

  @Test
  void accountNumberCheckRejectsFiveDigitsWrittenBypassingTheEntity() {
    Throwable thrown =
        catchThrowable(() ->
            entityManager
                .getEntityManager()
                .createNativeQuery(INSERT_ACCOUNT)
                .setParameter(ACCOUNT_NUMBER_PARAMETER, FIVE_DIGITS)
                .setParameter(CUSTOMER_ID_PARAMETER, JOSE_LEMA_ID)
                .executeUpdate());

    assertThat(thrown)
        .rootCause()
        .isInstanceOf(SQLException.class)
        .hasMessageContaining(ACCOUNT_NUMBER_CHECK_CONSTRAINT);
  }

  @Test
  void findAllReturnsRequestedPageInRequestedOrder() {
    accounts.save(joseLemaSavings());
    accounts.save(marianelaMontalvoChecking());
    accounts.save(juanOsorioSavings());

    Page<Account> page =
        accounts.findAll(PageRequest.of(FIRST_PAGE, PAGE_SIZE, Sort.by(ACCOUNT_NUMBER_PROPERTY)));

    assertThat(page.getContent())
        .extracting(Account::accountNumber)
        .containsExactly(MARIANELA_MONTALVO_CHECKING_NUMBER, JOSE_LEMA_SAVINGS_NUMBER);
    assertThat(page.getTotalElements()).isEqualTo(TOTAL_ACCOUNTS);
  }

  @Test
  void existsByAccountNumberTellsWhetherTheNumberIsTaken() {
    accounts.save(joseLemaSavings());

    boolean joseLemaTaken = accounts.existsByAccountNumber(JOSE_LEMA_SAVINGS_NUMBER);
    boolean marianelaTaken = accounts.existsByAccountNumber(MARIANELA_MONTALVO_CHECKING_NUMBER);

    assertThat(joseLemaTaken).isTrue();
    assertThat(marianelaTaken).isFalse();
  }

  @Test
  void findByAccountNumberReturnsEmptyForUnknownNumber() {
    accounts.save(joseLemaSavings());

    Optional<Account> found = accounts.findByAccountNumber(UNOPENED_ACCOUNT_NUMBER);

    assertThat(found).isEmpty();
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
