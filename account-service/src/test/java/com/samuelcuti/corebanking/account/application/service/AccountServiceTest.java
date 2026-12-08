package com.samuelcuti.corebanking.account.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.AdditionalAnswers.returnsFirstArg;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.samuelcuti.corebanking.account.application.port.in.OpenAccountCommand;
import com.samuelcuti.corebanking.account.application.port.in.ReplaceAccountCommand;
import com.samuelcuti.corebanking.account.application.port.in.UpdateAccountCommand;
import com.samuelcuti.corebanking.account.application.port.out.AccountRepository;
import com.samuelcuti.corebanking.account.application.port.out.CustomerSnapshotRepository;
import com.samuelcuti.corebanking.account.application.port.out.TransactionRepository;
import com.samuelcuti.corebanking.account.domain.exception.AccountAlreadyExistsException;
import com.samuelcuti.corebanking.account.domain.exception.AccountBusyException;
import com.samuelcuti.corebanking.account.domain.exception.AccountHasBalanceException;
import com.samuelcuti.corebanking.account.domain.exception.AccountInactiveException;
import com.samuelcuti.corebanking.account.domain.exception.AccountNotFoundException;
import com.samuelcuti.corebanking.account.domain.exception.CustomerInactiveException;
import com.samuelcuti.corebanking.account.domain.exception.CustomerNotSynchronizedException;
import com.samuelcuti.corebanking.account.domain.exception.InitialBalanceLockedException;
import com.samuelcuti.corebanking.account.domain.model.Account;
import com.samuelcuti.corebanking.account.domain.model.AccountType;
import com.samuelcuti.corebanking.account.domain.model.CustomerRevision;
import com.samuelcuti.corebanking.account.domain.model.CustomerSnapshot;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

@ExtendWith(MockitoExtension.class)
class AccountServiceTest {

  private static final UUID JOSE_LEMA_ID = UUID.fromString("9a3e5c1b-7d2f-4b8a-a6e4-2c1f0d9b7e35");
  private static final UUID MARIANELA_MONTALVO_ID =
      UUID.fromString("5c2d8e4f-1a3b-4c6d-9e8f-7a1b2c3d4e5f");
  private static final UUID JUAN_OSORIO_ID =
      UUID.fromString("8f1c3a7e-2b9d-4e6f-a1c5-7d3b9e2f4a68");
  private static final String JOSE_LEMA_NAME = "Jose Lema";
  private static final UUID CREATED_EVENT_ID =
      UUID.fromString("0b8e4c3a-9d2f-4a61-8e57-1c6f2a9d3b40");
  private static final UUID DEACTIVATED_EVENT_ID =
      UUID.fromString("1d7e9f2a-4b6c-4d8e-a0f1-3b5c7d9e2f16");
  private static final long CREATED_VERSION = 1L;
  private static final long DEACTIVATED_VERSION = 2L;
  private static final Instant SYNCHRONIZED_AT = Instant.parse("2026-12-07T15:30:01.000001Z");
  private static final String JOSE_LEMA_SAVINGS_NUMBER = "478758";
  private static final String MARIANELA_MONTALVO_CHECKING_NUMBER = "225487";
  private static final String JUAN_OSORIO_SAVINGS_NUMBER = "495878";
  private static final String UNOPENED_ACCOUNT_NUMBER = "585545";
  private static final BigDecimal JOSE_LEMA_INITIAL_BALANCE = new BigDecimal("2000");
  private static final BigDecimal MARIANELA_MONTALVO_INITIAL_BALANCE = new BigDecimal("100");
  private static final BigDecimal REPLACED_INITIAL_BALANCE = new BigDecimal("1000");
  private static final BigDecimal JOSE_LEMA_INITIAL_BALANCE_WITH_CENTS = new BigDecimal("2000.00");
  private static final BigDecimal JOSE_LEMA_WITHDRAWAL = new BigDecimal("-575");
  private static final BigDecimal JOSE_LEMA_BALANCE_AFTER_WITHDRAWAL = new BigDecimal("1425");
  private static final BigDecimal JUAN_OSORIO_REQUESTED_INITIAL_BALANCE = new BigDecimal("150");
  private static final Instant MOVEMENT_TIME = Instant.parse("2026-02-10T14:30:00Z");
  private static final String INITIAL_BALANCE_LOCKED_CODE = "INITIAL_BALANCE_LOCKED";
  private static final int FIRST_PAGE = 0;
  private static final int PAGE_SIZE = 20;
  private static final long TOTAL_ACCOUNTS = 2L;
  private static final String CUSTOMER_NOT_SYNCHRONIZED_CODE = "CUSTOMER_NOT_SYNCHRONIZED";
  private static final String CUSTOMER_INACTIVE_CODE = "CUSTOMER_INACTIVE";
  private static final String ACCOUNT_ALREADY_EXISTS_CODE = "ACCOUNT_ALREADY_EXISTS";
  private static final String ACCOUNT_NOT_FOUND_CODE = "ACCOUNT_NOT_FOUND";
  private static final String ACCOUNT_INACTIVE_CODE = "ACCOUNT_INACTIVE";
  private static final String ACCOUNT_HAS_BALANCE_CODE = "ACCOUNT_HAS_BALANCE";

  @Mock private AccountRepository accountRepository;
  @Mock private CustomerSnapshotRepository customerSnapshotRepository;
  @Mock private TransactionRepository transactionRepository;
  @Captor private ArgumentCaptor<Account> savedAccount;

  private AccountService accountService;

  @BeforeEach
  void createService() {
    accountService =
        new AccountService(accountRepository, customerSnapshotRepository, transactionRepository);
  }

  @Test
  void openSavesActiveAccountOfSynchronizedActiveCustomer() {
    when(customerSnapshotRepository.findById(JOSE_LEMA_ID))
        .thenReturn(Optional.of(joseLemaActiveSnapshot()));
    when(accountRepository.existsByAccountNumber(JOSE_LEMA_SAVINGS_NUMBER)).thenReturn(false);
    when(accountRepository.save(any(Account.class))).thenAnswer(returnsFirstArg());

    Account opened = accountService.open(openJoseLemaSavings());

    verify(accountRepository).save(savedAccount.capture());
    assertThat(opened).isSameAs(savedAccount.getValue());
    assertThat(opened).usingRecursiveComparison().isEqualTo(joseLemaSavings());
  }

  @Test
  void openFailsWithCustomerNotSynchronizedBeforeCheckingAccountNumber() {
    when(customerSnapshotRepository.findById(JOSE_LEMA_ID)).thenReturn(Optional.empty());

    CustomerNotSynchronizedException exception =
        catchThrowableOfType(
            CustomerNotSynchronizedException.class,
            () -> accountService.open(openJoseLemaSavings()));

    assertThat(exception.errorCode()).isEqualTo(CUSTOMER_NOT_SYNCHRONIZED_CODE);
    assertThat(exception.messageArguments()).containsExactly(JOSE_LEMA_ID.toString());
    verifyNoInteractions(accountRepository);
  }

  @Test
  void openFailsWithCustomerInactiveBeforeCheckingAccountNumber() {
    when(customerSnapshotRepository.findById(JOSE_LEMA_ID))
        .thenReturn(Optional.of(joseLemaInactiveSnapshot()));

    CustomerInactiveException exception =
        catchThrowableOfType(
            CustomerInactiveException.class, () -> accountService.open(openJoseLemaSavings()));

    assertThat(exception.errorCode()).isEqualTo(CUSTOMER_INACTIVE_CODE);
    assertThat(exception.messageArguments()).containsExactly(JOSE_LEMA_ID.toString());
    verifyNoInteractions(accountRepository);
  }

  @Test
  void openFailsWithAccountAlreadyExistsWithoutSaving() {
    when(customerSnapshotRepository.findById(JOSE_LEMA_ID))
        .thenReturn(Optional.of(joseLemaActiveSnapshot()));
    when(accountRepository.existsByAccountNumber(JOSE_LEMA_SAVINGS_NUMBER)).thenReturn(true);

    AccountAlreadyExistsException exception =
        catchThrowableOfType(
            AccountAlreadyExistsException.class, () -> accountService.open(openJoseLemaSavings()));

    assertThat(exception.errorCode()).isEqualTo(ACCOUNT_ALREADY_EXISTS_CODE);
    assertThat(exception.messageArguments()).containsExactly(JOSE_LEMA_SAVINGS_NUMBER);
    verify(accountRepository, never()).save(any());
  }

  @Test
  void getReturnsAccountFoundByNumber() {
    Account joseLema = joseLemaSavings();
    when(accountRepository.findByAccountNumber(JOSE_LEMA_SAVINGS_NUMBER))
        .thenReturn(Optional.of(joseLema));

    Account found = accountService.get(JOSE_LEMA_SAVINGS_NUMBER);

    assertThat(found).isSameAs(joseLema);
  }

  @Test
  void getFailsWithAccountNotFoundForUnknownNumber() {
    when(accountRepository.findByAccountNumber(UNOPENED_ACCOUNT_NUMBER))
        .thenReturn(Optional.empty());

    AccountNotFoundException exception =
        catchThrowableOfType(
            AccountNotFoundException.class, () -> accountService.get(UNOPENED_ACCOUNT_NUMBER));

    assertAccountNotFound(exception);
  }

  @Test
  void listReturnsThePageOfTheRepository() {
    Pageable firstPage = PageRequest.of(FIRST_PAGE, PAGE_SIZE);
    Page<Account> page =
        new PageImpl<>(
            List.of(joseLemaSavings(), marianelaMontalvoChecking()), firstPage, TOTAL_ACCOUNTS);
    when(accountRepository.findAll(firstPage)).thenReturn(page);

    Page<Account> listed = accountService.list(firstPage);

    assertThat(listed).isSameAs(page);
  }

  @Test
  void replaceChangesTypeAndBothBalancesOfLockedAccount() {
    Account joseLema = joseLemaSavings();
    when(accountRepository.findLockedByAccountNumber(JOSE_LEMA_SAVINGS_NUMBER))
        .thenReturn(Optional.of(joseLema));
    when(accountRepository.save(joseLema)).thenReturn(joseLema);

    Account replaced =
        accountService.replace(
            new ReplaceAccountCommand(
                JOSE_LEMA_SAVINGS_NUMBER, AccountType.CHECKING, REPLACED_INITIAL_BALANCE));

    assertThat(replaced).isSameAs(joseLema);
    assertThat(replaced.type()).isEqualTo(AccountType.CHECKING);
    assertThat(replaced.initialBalance()).isEqualByComparingTo(REPLACED_INITIAL_BALANCE);
    assertThat(replaced.availableBalance()).isEqualByComparingTo(REPLACED_INITIAL_BALANCE);
    verifyNoInteractions(customerSnapshotRepository);
  }

  @Test
  void replaceFailsWithAccountNotFoundForUnknownNumber() {
    when(accountRepository.findLockedByAccountNumber(UNOPENED_ACCOUNT_NUMBER))
        .thenReturn(Optional.empty());

    AccountNotFoundException exception =
        catchThrowableOfType(
            AccountNotFoundException.class,
            () ->
                accountService.replace(
                    new ReplaceAccountCommand(
                        UNOPENED_ACCOUNT_NUMBER, AccountType.CHECKING, REPLACED_INITIAL_BALANCE)));

    assertAccountNotFound(exception);
    verify(accountRepository, never()).save(any());
  }

  @Test
  void replaceFailsWithAccountInactiveWithoutSaving() {
    when(accountRepository.findLockedByAccountNumber(JUAN_OSORIO_SAVINGS_NUMBER))
        .thenReturn(Optional.of(inactiveJuanOsorioSavings()));

    AccountInactiveException exception =
        catchThrowableOfType(
            AccountInactiveException.class,
            () ->
                accountService.replace(
                    new ReplaceAccountCommand(
                        JUAN_OSORIO_SAVINGS_NUMBER, AccountType.CHECKING, BigDecimal.ZERO)));

    assertThat(exception.errorCode()).isEqualTo(ACCOUNT_INACTIVE_CODE);
    assertThat(exception.messageArguments()).containsExactly(JUAN_OSORIO_SAVINGS_NUMBER);
    verify(accountRepository, never()).save(any());
  }

  @Test
  void updateWithOnlyTypeKeepsBothBalances() {
    Account joseLema = joseLemaSavings();
    when(accountRepository.findLockedByAccountNumber(JOSE_LEMA_SAVINGS_NUMBER))
        .thenReturn(Optional.of(joseLema));
    when(accountRepository.save(joseLema)).thenReturn(joseLema);

    Account updated =
        accountService.update(
            new UpdateAccountCommand(JOSE_LEMA_SAVINGS_NUMBER, AccountType.CHECKING, null));

    assertThat(updated.type()).isEqualTo(AccountType.CHECKING);
    assertThat(updated.initialBalance()).isEqualByComparingTo(JOSE_LEMA_INITIAL_BALANCE);
    assertThat(updated.availableBalance()).isEqualByComparingTo(JOSE_LEMA_INITIAL_BALANCE);
    verifyNoInteractions(customerSnapshotRepository);
  }

  @Test
  void updateWithOnlyInitialBalanceKeepsType() {
    Account joseLema = joseLemaSavings();
    when(accountRepository.findLockedByAccountNumber(JOSE_LEMA_SAVINGS_NUMBER))
        .thenReturn(Optional.of(joseLema));
    when(accountRepository.save(joseLema)).thenReturn(joseLema);

    Account updated =
        accountService.update(
            new UpdateAccountCommand(JOSE_LEMA_SAVINGS_NUMBER, null, REPLACED_INITIAL_BALANCE));

    assertThat(updated.type()).isEqualTo(AccountType.SAVINGS);
    assertThat(updated.initialBalance()).isEqualByComparingTo(REPLACED_INITIAL_BALANCE);
    assertThat(updated.availableBalance()).isEqualByComparingTo(REPLACED_INITIAL_BALANCE);
    verifyNoInteractions(customerSnapshotRepository);
  }

  @Test
  void updateWithoutChangesReturnsAccountWithoutLockingOrSaving() {
    Account joseLema = joseLemaSavings();
    when(accountRepository.findByAccountNumber(JOSE_LEMA_SAVINGS_NUMBER))
        .thenReturn(Optional.of(joseLema));

    Account updated =
        accountService.update(new UpdateAccountCommand(JOSE_LEMA_SAVINGS_NUMBER, null, null));

    assertThat(updated).isSameAs(joseLema);
    verify(accountRepository, never()).findLockedByAccountNumber(any());
    verify(accountRepository, never()).save(any());
  }

  @Test
  void updateFailsWithAccountNotFoundForUnknownNumber() {
    when(accountRepository.findLockedByAccountNumber(UNOPENED_ACCOUNT_NUMBER))
        .thenReturn(Optional.empty());

    AccountNotFoundException exception =
        catchThrowableOfType(
            AccountNotFoundException.class,
            () ->
                accountService.update(
                    new UpdateAccountCommand(UNOPENED_ACCOUNT_NUMBER, AccountType.CHECKING, null)));

    assertAccountNotFound(exception);
    verify(accountRepository, never()).save(any());
  }

  @Test
  void updateFailsWithAccountBusyWhenAccountLockIsNotAcquired() {
    AccountBusyException busy = new AccountBusyException();
    when(accountRepository.findLockedByAccountNumber(JOSE_LEMA_SAVINGS_NUMBER)).thenThrow(busy);

    Throwable thrown =
        catchThrowable(() ->
            accountService.update(
                new UpdateAccountCommand(JOSE_LEMA_SAVINGS_NUMBER, AccountType.CHECKING, null)));

    assertThat(thrown).isSameAs(busy);
    verify(accountRepository, never()).save(any());
  }

  @Test
  void deactivateSavesAccountWithZeroBalanceAsInactive() {
    Account juanOsorio = juanOsorioSavings();
    when(accountRepository.findLockedByAccountNumber(JUAN_OSORIO_SAVINGS_NUMBER))
        .thenReturn(Optional.of(juanOsorio));

    accountService.deactivate(JUAN_OSORIO_SAVINGS_NUMBER);

    verify(accountRepository).save(juanOsorio);
    assertThat(juanOsorio.active()).isFalse();
    verifyNoInteractions(customerSnapshotRepository);
  }

  @Test
  void deactivateFailsWithAccountHasBalanceWithoutSaving() {
    Account joseLema = joseLemaSavings();
    when(accountRepository.findLockedByAccountNumber(JOSE_LEMA_SAVINGS_NUMBER))
        .thenReturn(Optional.of(joseLema));

    AccountHasBalanceException exception =
        catchThrowableOfType(
            AccountHasBalanceException.class,
            () -> accountService.deactivate(JOSE_LEMA_SAVINGS_NUMBER));

    assertThat(exception.errorCode()).isEqualTo(ACCOUNT_HAS_BALANCE_CODE);
    assertThat(exception.messageArguments()).containsExactly(JOSE_LEMA_SAVINGS_NUMBER);
    assertThat(joseLema.active()).isTrue();
    verify(accountRepository, never()).save(any());
  }

  @Test
  void deactivateFailsWithAccountNotFoundForUnknownNumber() {
    when(accountRepository.findLockedByAccountNumber(UNOPENED_ACCOUNT_NUMBER))
        .thenReturn(Optional.empty());

    AccountNotFoundException exception =
        catchThrowableOfType(
            AccountNotFoundException.class,
            () -> accountService.deactivate(UNOPENED_ACCOUNT_NUMBER));

    assertAccountNotFound(exception);
    verify(accountRepository, never()).save(any());
  }

  @Test
  void replaceShouldFailWithInitialBalanceLockedWhenAccountHasTransactions() {
    Account joseLema = joseLemaSavingsAfterWithdrawal();
    when(accountRepository.findLockedByAccountNumber(JOSE_LEMA_SAVINGS_NUMBER))
        .thenReturn(Optional.of(joseLema));
    when(transactionRepository.existsByAccountNumber(JOSE_LEMA_SAVINGS_NUMBER)).thenReturn(true);
    ReplaceAccountCommand command =
        new ReplaceAccountCommand(
            JOSE_LEMA_SAVINGS_NUMBER, AccountType.SAVINGS, REPLACED_INITIAL_BALANCE);

    InitialBalanceLockedException exception =
        catchThrowableOfType(
            InitialBalanceLockedException.class, () -> accountService.replace(command));

    assertInitialBalanceLocked(exception, joseLema);
    verify(accountRepository, never()).save(any());
  }

  @Test
  void replaceChangesInitialBalanceWhenAccountHasNoTransactions() {
    Account joseLema = joseLemaSavings();
    when(accountRepository.findLockedByAccountNumber(JOSE_LEMA_SAVINGS_NUMBER))
        .thenReturn(Optional.of(joseLema));
    when(transactionRepository.existsByAccountNumber(JOSE_LEMA_SAVINGS_NUMBER)).thenReturn(false);
    ReplaceAccountCommand command =
        new ReplaceAccountCommand(
            JOSE_LEMA_SAVINGS_NUMBER, AccountType.SAVINGS, REPLACED_INITIAL_BALANCE);

    accountService.replace(command);

    assertThat(joseLema.initialBalance()).isEqualByComparingTo(REPLACED_INITIAL_BALANCE);
    assertThat(joseLema.availableBalance()).isEqualByComparingTo(REPLACED_INITIAL_BALANCE);
    verify(accountRepository).save(joseLema);
  }

  @Test
  void replaceWithSameInitialBalanceInAnotherScaleDoesNotCheckTransactions() {
    Account joseLema = joseLemaSavingsAfterWithdrawal();
    when(accountRepository.findLockedByAccountNumber(JOSE_LEMA_SAVINGS_NUMBER))
        .thenReturn(Optional.of(joseLema));
    ReplaceAccountCommand command =
        new ReplaceAccountCommand(
            JOSE_LEMA_SAVINGS_NUMBER, AccountType.SAVINGS, JOSE_LEMA_INITIAL_BALANCE_WITH_CENTS);

    accountService.replace(command);

    verify(transactionRepository, never()).existsByAccountNumber(any());
    assertThat(joseLema.initialBalance()).isEqualByComparingTo(JOSE_LEMA_INITIAL_BALANCE);
    assertThat(joseLema.availableBalance())
        .isEqualByComparingTo(JOSE_LEMA_BALANCE_AFTER_WITHDRAWAL);
    verify(accountRepository).save(joseLema);
  }

  @Test
  void replaceOnInactiveAccountFailsBeforeCheckingTransactions() {
    when(accountRepository.findLockedByAccountNumber(JUAN_OSORIO_SAVINGS_NUMBER))
        .thenReturn(Optional.of(inactiveJuanOsorioSavings()));
    ReplaceAccountCommand command =
        new ReplaceAccountCommand(
            JUAN_OSORIO_SAVINGS_NUMBER, AccountType.SAVINGS, JUAN_OSORIO_REQUESTED_INITIAL_BALANCE);

    AccountInactiveException exception =
        catchThrowableOfType(AccountInactiveException.class, () -> accountService.replace(command));

    assertThat(exception.errorCode()).isEqualTo(ACCOUNT_INACTIVE_CODE);
    verify(transactionRepository, never()).existsByAccountNumber(any());
    verify(accountRepository, never()).save(any());
  }

  @Test
  void updateWithOnlyTypeDoesNotCheckTransactions() {
    Account joseLema = joseLemaSavingsAfterWithdrawal();
    when(accountRepository.findLockedByAccountNumber(JOSE_LEMA_SAVINGS_NUMBER))
        .thenReturn(Optional.of(joseLema));
    UpdateAccountCommand command =
        new UpdateAccountCommand(JOSE_LEMA_SAVINGS_NUMBER, AccountType.CHECKING, null);

    accountService.update(command);

    verify(transactionRepository, never()).existsByAccountNumber(any());
    assertThat(joseLema.type()).isEqualTo(AccountType.CHECKING);
    assertThat(joseLema.availableBalance())
        .isEqualByComparingTo(JOSE_LEMA_BALANCE_AFTER_WITHDRAWAL);
  }

  @Test
  void updateShouldFailWithInitialBalanceLockedWhenAccountHasTransactions() {
    Account joseLema = joseLemaSavingsAfterWithdrawal();
    when(accountRepository.findLockedByAccountNumber(JOSE_LEMA_SAVINGS_NUMBER))
        .thenReturn(Optional.of(joseLema));
    when(transactionRepository.existsByAccountNumber(JOSE_LEMA_SAVINGS_NUMBER)).thenReturn(true);
    UpdateAccountCommand command =
        new UpdateAccountCommand(JOSE_LEMA_SAVINGS_NUMBER, null, REPLACED_INITIAL_BALANCE);

    InitialBalanceLockedException exception =
        catchThrowableOfType(
            InitialBalanceLockedException.class, () -> accountService.update(command));

    assertInitialBalanceLocked(exception, joseLema);
    verify(accountRepository, never()).save(any());
  }

  @Test
  void updateOfInitialBalanceOnInactiveAccountFailsBeforeCheckingTransactions() {
    when(accountRepository.findLockedByAccountNumber(JUAN_OSORIO_SAVINGS_NUMBER))
        .thenReturn(Optional.of(inactiveJuanOsorioSavings()));
    UpdateAccountCommand command =
        new UpdateAccountCommand(
            JUAN_OSORIO_SAVINGS_NUMBER, null, JUAN_OSORIO_REQUESTED_INITIAL_BALANCE);

    AccountInactiveException exception =
        catchThrowableOfType(AccountInactiveException.class, () -> accountService.update(command));

    assertThat(exception.errorCode()).isEqualTo(ACCOUNT_INACTIVE_CODE);
    verify(transactionRepository, never()).existsByAccountNumber(any());
    verify(accountRepository, never()).save(any());
  }

  private static void assertInitialBalanceLocked(
      InitialBalanceLockedException exception, Account joseLema) {
    assertThat(exception.errorCode()).isEqualTo(INITIAL_BALANCE_LOCKED_CODE);
    assertThat(exception.messageArguments()).containsExactly(JOSE_LEMA_SAVINGS_NUMBER);
    assertThat(joseLema.initialBalance()).isEqualByComparingTo(JOSE_LEMA_INITIAL_BALANCE);
    assertThat(joseLema.availableBalance())
        .isEqualByComparingTo(JOSE_LEMA_BALANCE_AFTER_WITHDRAWAL);
  }

  private static Account joseLemaSavingsAfterWithdrawal() {
    Account account = joseLemaSavings();
    account.apply(JOSE_LEMA_WITHDRAWAL, MOVEMENT_TIME);
    return account;
  }

  private static void assertAccountNotFound(AccountNotFoundException exception) {
    assertThat(exception.errorCode()).isEqualTo(ACCOUNT_NOT_FOUND_CODE);
    assertThat(exception.messageArguments()).containsExactly(UNOPENED_ACCOUNT_NUMBER);
  }

  private static OpenAccountCommand openJoseLemaSavings() {
    return new OpenAccountCommand(
        JOSE_LEMA_SAVINGS_NUMBER, AccountType.SAVINGS, JOSE_LEMA_INITIAL_BALANCE, JOSE_LEMA_ID);
  }

  private static CustomerSnapshot joseLemaActiveSnapshot() {
    return CustomerSnapshot.capture(
        new CustomerRevision(JOSE_LEMA_ID, CREATED_VERSION, JOSE_LEMA_NAME, true, CREATED_EVENT_ID),
        SYNCHRONIZED_AT);
  }

  private static CustomerSnapshot joseLemaInactiveSnapshot() {
    return CustomerSnapshot.capture(
        new CustomerRevision(
            JOSE_LEMA_ID, DEACTIVATED_VERSION, JOSE_LEMA_NAME, false, DEACTIVATED_EVENT_ID),
        SYNCHRONIZED_AT);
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

  private static Account inactiveJuanOsorioSavings() {
    Account account = juanOsorioSavings();
    account.deactivate();
    return account;
  }
}
