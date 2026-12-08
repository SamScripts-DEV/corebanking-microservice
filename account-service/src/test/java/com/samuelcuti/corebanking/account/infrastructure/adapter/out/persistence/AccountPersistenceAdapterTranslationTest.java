package com.samuelcuti.corebanking.account.infrastructure.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.Mockito.when;

import com.samuelcuti.corebanking.account.domain.exception.AccountBusyException;
import com.samuelcuti.corebanking.account.domain.model.Account;
import com.samuelcuti.corebanking.account.domain.model.AccountType;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.util.UUID;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.DataIntegrityViolationException;

@ExtendWith(MockitoExtension.class)
class AccountPersistenceAdapterTranslationTest {

  private static final UUID JOSE_LEMA_ID = UUID.fromString("9a3e5c1b-7d2f-4b8a-a6e4-2c1f0d9b7e35");
  private static final String JOSE_LEMA_SAVINGS_NUMBER = "478758";
  private static final BigDecimal JOSE_LEMA_INITIAL_BALANCE = new BigDecimal("2000");
  private static final String NOT_NULL_PROPERTY_FAILURE =
      "not-null property references a null value";
  private static final String CHECK_VIOLATION_FAILURE =
      "new row for relation \"account\" violates check constraint";
  private static final String CHECK_VIOLATION_SQL_STATE = "23514";
  private static final String AVAILABLE_BALANCE_CHECK_CONSTRAINT = "ck_account_available_balance";
  private static final String LOCK_TIMEOUT_FAILURE = "canceling statement due to lock timeout";
  private static final String ACCOUNT_BUSY_CODE = "ACCOUNT_BUSY";

  @Mock private AccountJpaRepository accountJpaRepository;

  private AccountPersistenceAdapter adapter;

  @BeforeEach
  void createAdapter() {
    adapter = new AccountPersistenceAdapter(accountJpaRepository);
  }

  @Test
  void saveRethrowsIntegrityViolationWithoutHibernateConstraintCause() {
    Account joseLema =
        Account.open(
            JOSE_LEMA_SAVINGS_NUMBER, AccountType.SAVINGS, JOSE_LEMA_INITIAL_BALANCE, JOSE_LEMA_ID);
    DataIntegrityViolationException violation =
        new DataIntegrityViolationException(NOT_NULL_PROPERTY_FAILURE);
    when(accountJpaRepository.saveAndFlush(joseLema)).thenThrow(violation);

    Throwable thrown = catchThrowable(() -> adapter.save(joseLema));

    assertThat(thrown).isSameAs(violation);
  }

  @Test
  void saveRethrowsViolationOfConstraintOtherThanUniqueAccountNumber() {
    Account joseLema =
        Account.open(
            JOSE_LEMA_SAVINGS_NUMBER, AccountType.SAVINGS, JOSE_LEMA_INITIAL_BALANCE, JOSE_LEMA_ID);
    DataIntegrityViolationException violation =
        new DataIntegrityViolationException(
            CHECK_VIOLATION_FAILURE,
            new ConstraintViolationException(
                CHECK_VIOLATION_FAILURE,
                new SQLException(CHECK_VIOLATION_FAILURE, CHECK_VIOLATION_SQL_STATE),
                AVAILABLE_BALANCE_CHECK_CONSTRAINT));
    when(accountJpaRepository.saveAndFlush(joseLema)).thenThrow(violation);

    Throwable thrown = catchThrowable(() -> adapter.save(joseLema));

    assertThat(thrown).isSameAs(violation);
  }

  @Test
  void findLockedByAccountNumberTranslatesLockFailureToAccountBusy() {
    when(accountJpaRepository.findLockedByAccountNumber(JOSE_LEMA_SAVINGS_NUMBER))
        .thenThrow(new CannotAcquireLockException(LOCK_TIMEOUT_FAILURE));

    Throwable thrown =
        catchThrowable(() -> adapter.findLockedByAccountNumber(JOSE_LEMA_SAVINGS_NUMBER));

    assertThat(thrown)
        .isExactlyInstanceOf(AccountBusyException.class)
        .hasMessage(ACCOUNT_BUSY_CODE);
  }
}
