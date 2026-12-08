package com.samuelcuti.corebanking.account.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.AdditionalAnswers.returnsFirstArg;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.samuelcuti.corebanking.account.application.port.in.CorrectTransactionCommand;
import com.samuelcuti.corebanking.account.application.port.in.RegisterTransactionCommand;
import com.samuelcuti.corebanking.account.application.port.out.AccountRepository;
import com.samuelcuti.corebanking.account.application.port.out.CustomerSnapshotRepository;
import com.samuelcuti.corebanking.account.application.port.out.TransactionRepository;
import com.samuelcuti.corebanking.account.domain.exception.AccountNotFoundException;
import com.samuelcuti.corebanking.account.domain.exception.CustomerInactiveException;
import com.samuelcuti.corebanking.account.domain.exception.CustomerNotSynchronizedException;
import com.samuelcuti.corebanking.account.domain.exception.InsufficientFundsException;
import com.samuelcuti.corebanking.account.domain.exception.TransactionAlreadyReversedException;
import com.samuelcuti.corebanking.account.domain.exception.TransactionNotFoundException;
import com.samuelcuti.corebanking.account.domain.model.Account;
import com.samuelcuti.corebanking.account.domain.model.AccountType;
import com.samuelcuti.corebanking.account.domain.model.CustomerRevision;
import com.samuelcuti.corebanking.account.domain.model.CustomerSnapshot;
import com.samuelcuti.corebanking.account.domain.model.Transaction;
import com.samuelcuti.corebanking.account.domain.model.TransactionStatus;
import com.samuelcuti.corebanking.account.domain.model.TransactionType;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

@ExtendWith(MockitoExtension.class)
class TransactionServiceTest {

  private static final UUID JOSE_LEMA_ID = UUID.fromString("9a3e5c1b-7d2f-4b8a-a6e4-2c1f0d9b7e35");
  private static final UUID JUAN_OSORIO_ID =
      UUID.fromString("8f1c3a7e-2b9d-4e6f-a1c5-7d3b9e2f4a68");
  private static final String JOSE_LEMA_NAME = "Jose Lema";
  private static final String JUAN_OSORIO_NAME = "Juan Osorio";
  private static final UUID CREATED_EVENT_ID =
      UUID.fromString("0b8e4c3a-9d2f-4a61-8e57-1c6f2a9d3b40");
  private static final UUID DEACTIVATED_EVENT_ID =
      UUID.fromString("1d7e9f2a-4b6c-4d8e-a0f1-3b5c7d9e2f16");
  private static final long CREATED_VERSION = 1L;
  private static final long DEACTIVATED_VERSION = 2L;
  private static final Instant SYNCHRONIZED_AT = Instant.parse("2026-02-10T14:00:00Z");
  private static final UUID UNKNOWN_TRANSACTION_ID =
      UUID.fromString("3e7a1c9d-5b2f-4d8e-9a6c-1f4b7d2e8c53");
  private static final String JOSE_LEMA_SAVINGS_NUMBER = "478758";
  private static final String JUAN_OSORIO_SAVINGS_NUMBER = "495878";
  private static final String UNOPENED_ACCOUNT_NUMBER = "585545";
  private static final BigDecimal JOSE_LEMA_INITIAL_BALANCE = new BigDecimal("2000");
  private static final BigDecimal JOSE_LEMA_WITHDRAWAL = new BigDecimal("-575");
  private static final BigDecimal JOSE_LEMA_WITHDRAWAL_REFUND = new BigDecimal("575");
  private static final BigDecimal JOSE_LEMA_BALANCE_AFTER_WITHDRAWAL = new BigDecimal("1425");
  private static final BigDecimal JOSE_LEMA_CORRECTED_WITHDRAWAL = new BigDecimal("-500");
  private static final BigDecimal JOSE_LEMA_BALANCE_AFTER_CORRECTION = new BigDecimal("1500");
  private static final BigDecimal JUAN_OSORIO_DEPOSIT = new BigDecimal("150");
  private static final BigDecimal JUAN_OSORIO_DEPOSIT_REFUND = new BigDecimal("-150");
  private static final BigDecimal JUAN_OSORIO_UNCOVERED_WITHDRAWAL = new BigDecimal("-200");
  private static final Instant PREVIOUS_MOVEMENT_TIME = Instant.parse("2026-02-10T14:30:00Z");
  private static final Instant PREVIOUS_REVERSAL_TIME = Instant.parse("2026-02-10T14:45:00Z");
  private static final Instant CLOCK_INSTANT = Instant.parse("2026-02-10T15:00:00.123456789Z");
  private static final Instant OCCURRED_AT_IN_MICROS = Instant.parse("2026-02-10T15:00:00.123456Z");
  private static final int MONEY_SCALE = 2;
  private static final int POSTINGS_PER_CORRECTION = 2;
  private static final int FIRST_PAGE = 0;
  private static final int PAGE_SIZE = 20;
  private static final String ACCOUNT_NOT_FOUND_CODE = "ACCOUNT_NOT_FOUND";
  private static final String CUSTOMER_NOT_SYNCHRONIZED_CODE = "CUSTOMER_NOT_SYNCHRONIZED";
  private static final String CUSTOMER_INACTIVE_CODE = "CUSTOMER_INACTIVE";
  private static final String INSUFFICIENT_FUNDS_CODE = "INSUFFICIENT_FUNDS";
  private static final String TRANSACTION_NOT_FOUND_CODE = "TRANSACTION_NOT_FOUND";
  private static final String TRANSACTION_ALREADY_REVERSED_CODE = "TRANSACTION_ALREADY_REVERSED";

  @Mock private AccountRepository accountRepository;
  @Mock private TransactionRepository transactionRepository;
  @Mock private CustomerSnapshotRepository customerSnapshotRepository;
  @Captor private ArgumentCaptor<Transaction> savedTransaction;

  private TransactionService transactionService;

  @BeforeEach
  void createService() {
    transactionService =
        new TransactionService(
            accountRepository,
            transactionRepository,
            customerSnapshotRepository,
            Clock.fixed(CLOCK_INSTANT, ZoneOffset.UTC));
  }

  @Nested
  class Register {

    @Test
    void withdrawalOf575FromJoseLemaSavingsLeavesBalanceOf1425() {
      Account joseLema = joseLemaSavings();
      givenLockedAccount(joseLema);
      givenSnapshot(activeSnapshotOf(JOSE_LEMA_ID, JOSE_LEMA_NAME));
      when(transactionRepository.save(any(Transaction.class))).thenAnswer(returnsFirstArg());
      RegisterTransactionCommand command =
          new RegisterTransactionCommand(JOSE_LEMA_SAVINGS_NUMBER, JOSE_LEMA_WITHDRAWAL);

      Transaction registered = transactionService.register(command);

      verify(transactionRepository).save(savedTransaction.capture());
      assertThat(registered).isSameAs(savedTransaction.getValue());
      assertPosting(
          registered,
          TransactionType.WITHDRAWAL,
          JOSE_LEMA_WITHDRAWAL,
          JOSE_LEMA_BALANCE_AFTER_WITHDRAWAL);
      assertThat(registered.accountNumber()).isEqualTo(JOSE_LEMA_SAVINGS_NUMBER);
      assertThat(registered.status()).isEqualTo(TransactionStatus.POSTED);
      assertThat(joseLema.availableBalance())
          .isEqualByComparingTo(JOSE_LEMA_BALANCE_AFTER_WITHDRAWAL)
          .hasScaleOf(MONEY_SCALE);
      verify(accountRepository).save(joseLema);
      InOrder lookups = inOrder(accountRepository, customerSnapshotRepository);
      lookups.verify(accountRepository).findLockedByAccountNumber(JOSE_LEMA_SAVINGS_NUMBER);
      lookups.verify(customerSnapshotRepository).findById(JOSE_LEMA_ID);
    }

    @Test
    void registerShouldFailWhenAccountDoesNotExist() {
      when(accountRepository.findLockedByAccountNumber(UNOPENED_ACCOUNT_NUMBER))
          .thenReturn(Optional.empty());
      RegisterTransactionCommand command =
          new RegisterTransactionCommand(UNOPENED_ACCOUNT_NUMBER, JOSE_LEMA_WITHDRAWAL);

      AccountNotFoundException exception =
          catchThrowableOfType(
              AccountNotFoundException.class, () -> transactionService.register(command));

      assertThat(exception.errorCode()).isEqualTo(ACCOUNT_NOT_FOUND_CODE);
      assertThat(exception.messageArguments()).containsExactly(UNOPENED_ACCOUNT_NUMBER);
      verifyNoInteractions(customerSnapshotRepository, transactionRepository);
      verify(accountRepository, never()).save(any());
    }

    @Test
    void registerShouldFailWhenCustomerIsNotSynchronized() {
      Account joseLema = joseLemaSavings();
      givenLockedAccount(joseLema);
      when(customerSnapshotRepository.findById(JOSE_LEMA_ID)).thenReturn(Optional.empty());
      RegisterTransactionCommand command =
          new RegisterTransactionCommand(JOSE_LEMA_SAVINGS_NUMBER, JOSE_LEMA_WITHDRAWAL);

      CustomerNotSynchronizedException exception =
          catchThrowableOfType(
              CustomerNotSynchronizedException.class, () -> transactionService.register(command));

      assertThat(exception.errorCode()).isEqualTo(CUSTOMER_NOT_SYNCHRONIZED_CODE);
      assertThat(exception.messageArguments()).containsExactly(JOSE_LEMA_ID.toString());
      assertThat(joseLema.availableBalance()).isEqualByComparingTo(JOSE_LEMA_INITIAL_BALANCE);
      assertNothingSaved();
    }

    @Test
    void registerShouldFailWhenCustomerIsInactive() {
      Account joseLema = joseLemaSavings();
      givenLockedAccount(joseLema);
      givenSnapshot(joseLemaInactiveSnapshot());
      RegisterTransactionCommand command =
          new RegisterTransactionCommand(JOSE_LEMA_SAVINGS_NUMBER, JOSE_LEMA_WITHDRAWAL);

      CustomerInactiveException exception =
          catchThrowableOfType(
              CustomerInactiveException.class, () -> transactionService.register(command));

      assertThat(exception.errorCode()).isEqualTo(CUSTOMER_INACTIVE_CODE);
      assertThat(exception.messageArguments()).containsExactly(JOSE_LEMA_ID.toString());
      assertThat(joseLema.availableBalance()).isEqualByComparingTo(JOSE_LEMA_INITIAL_BALANCE);
      assertNothingSaved();
    }

    @Test
    void withdrawalShouldFailWhenBalanceIsInsufficient() {
      Account juanOsorio = juanOsorioSavings();
      givenLockedAccount(juanOsorio);
      givenSnapshot(activeSnapshotOf(JUAN_OSORIO_ID, JUAN_OSORIO_NAME));
      RegisterTransactionCommand command =
          new RegisterTransactionCommand(
              JUAN_OSORIO_SAVINGS_NUMBER, JUAN_OSORIO_UNCOVERED_WITHDRAWAL);

      InsufficientFundsException exception =
          catchThrowableOfType(
              InsufficientFundsException.class, () -> transactionService.register(command));

      assertThat(exception.errorCode()).isEqualTo(INSUFFICIENT_FUNDS_CODE);
      assertThat(juanOsorio.availableBalance()).isZero();
      assertNothingSaved();
    }
  }

  @Nested
  class Reverse {

    @Test
    void reversingJoseLemaWithdrawalRestoresBalanceTo2000WithoutConsultingCustomer() {
      Account joseLema = joseLemaSavings();
      Transaction withdrawal = joseLemaWithdrawalOn(joseLema);
      UUID withdrawalId = withdrawal.transactionId();
      givenStoredTransaction(withdrawal, joseLema);

      transactionService.reverse(withdrawalId);

      verify(transactionRepository).save(savedTransaction.capture());
      assertPosting(
          savedTransaction.getValue(),
          TransactionType.REVERSAL,
          JOSE_LEMA_WITHDRAWAL_REFUND,
          JOSE_LEMA_INITIAL_BALANCE);
      assertThat(withdrawal.status()).isEqualTo(TransactionStatus.REVERSED);
      assertThat(joseLema.availableBalance())
          .isEqualByComparingTo(JOSE_LEMA_INITIAL_BALANCE)
          .hasScaleOf(MONEY_SCALE);
      verify(accountRepository).save(joseLema);
      InOrder lookups = inOrder(transactionRepository, accountRepository);
      lookups.verify(transactionRepository).findAccountNumberOf(withdrawalId);
      lookups.verify(accountRepository).findLockedByAccountNumber(JOSE_LEMA_SAVINGS_NUMBER);
      lookups.verify(transactionRepository).findByTransactionId(withdrawalId);
      verifyNoInteractions(customerSnapshotRepository);
    }

    @Test
    void reverseShouldFailWhenTransactionDoesNotExist() {
      when(transactionRepository.findAccountNumberOf(UNKNOWN_TRANSACTION_ID))
          .thenReturn(Optional.empty());

      TransactionNotFoundException exception =
          catchThrowableOfType(
              TransactionNotFoundException.class,
              () -> transactionService.reverse(UNKNOWN_TRANSACTION_ID));

      assertTransactionNotFound(exception);
      verifyNoInteractions(accountRepository, customerSnapshotRepository);
      verify(transactionRepository, never()).save(any());
    }

    @Test
    void reverseShouldFailWhenTransactionIsMissingAfterLockingAccount() {
      Account joseLema = joseLemaSavings();
      when(transactionRepository.findAccountNumberOf(UNKNOWN_TRANSACTION_ID))
          .thenReturn(Optional.of(JOSE_LEMA_SAVINGS_NUMBER));
      givenLockedAccount(joseLema);
      when(transactionRepository.findByTransactionId(UNKNOWN_TRANSACTION_ID))
          .thenReturn(Optional.empty());

      TransactionNotFoundException exception =
          catchThrowableOfType(
              TransactionNotFoundException.class,
              () -> transactionService.reverse(UNKNOWN_TRANSACTION_ID));

      assertTransactionNotFound(exception);
      assertThat(joseLema.availableBalance()).isEqualByComparingTo(JOSE_LEMA_INITIAL_BALANCE);
      assertNothingSaved();
    }

    @Test
    void reversingTwiceShouldFailWithAlreadyReversed() {
      Account joseLema = joseLemaSavings();
      Transaction withdrawal = joseLemaWithdrawalOn(joseLema);
      joseLema.reverse(withdrawal, PREVIOUS_REVERSAL_TIME);
      UUID withdrawalId = withdrawal.transactionId();
      givenStoredTransaction(withdrawal, joseLema);

      TransactionAlreadyReversedException exception =
          catchThrowableOfType(
              TransactionAlreadyReversedException.class,
              () -> transactionService.reverse(withdrawalId));

      assertThat(exception.errorCode()).isEqualTo(TRANSACTION_ALREADY_REVERSED_CODE);
      assertThat(exception.messageArguments()).containsExactly(withdrawalId.toString());
      assertThat(joseLema.availableBalance()).isEqualByComparingTo(JOSE_LEMA_INITIAL_BALANCE);
      assertNothingSaved();
    }
  }

  @Nested
  class Correct {

    @Test
    void correctingJoseLemaWithdrawalTo500ReversesItAndLeavesBalanceOf1500() {
      Account joseLema = joseLemaSavings();
      Transaction withdrawal = joseLemaWithdrawalOn(joseLema);
      UUID withdrawalId = withdrawal.transactionId();
      givenStoredTransaction(withdrawal, joseLema);
      givenSnapshot(activeSnapshotOf(JOSE_LEMA_ID, JOSE_LEMA_NAME));
      when(transactionRepository.save(any(Transaction.class))).thenAnswer(returnsFirstArg());
      CorrectTransactionCommand command =
          new CorrectTransactionCommand(withdrawalId, JOSE_LEMA_CORRECTED_WITHDRAWAL);

      Transaction replacement = transactionService.correct(command);

      verify(transactionRepository, times(POSTINGS_PER_CORRECTION))
          .save(savedTransaction.capture());
      assertThat(savedTransaction.getAllValues())
          .satisfiesExactly(
              reversal ->
                  assertPosting(
                      reversal,
                      TransactionType.REVERSAL,
                      JOSE_LEMA_WITHDRAWAL_REFUND,
                      JOSE_LEMA_INITIAL_BALANCE),
              newWithdrawal ->
                  assertPosting(
                      newWithdrawal,
                      TransactionType.WITHDRAWAL,
                      JOSE_LEMA_CORRECTED_WITHDRAWAL,
                      JOSE_LEMA_BALANCE_AFTER_CORRECTION));
      assertThat(replacement).isSameAs(savedTransaction.getValue());
      assertThat(withdrawal.status()).isEqualTo(TransactionStatus.REVERSED);
      assertThat(joseLema.availableBalance())
          .isEqualByComparingTo(JOSE_LEMA_BALANCE_AFTER_CORRECTION)
          .hasScaleOf(MONEY_SCALE);
      verify(accountRepository).save(joseLema);
      InOrder lookups =
          inOrder(transactionRepository, accountRepository, customerSnapshotRepository);
      lookups.verify(transactionRepository).findAccountNumberOf(withdrawalId);
      lookups.verify(accountRepository).findLockedByAccountNumber(JOSE_LEMA_SAVINGS_NUMBER);
      lookups.verify(transactionRepository).findByTransactionId(withdrawalId);
      lookups.verify(customerSnapshotRepository).findById(JOSE_LEMA_ID);
    }

    @Test
    void correctShouldFailWhenCustomerIsInactiveAndKeepOriginalPosted() {
      Account joseLema = joseLemaSavings();
      Transaction withdrawal = joseLemaWithdrawalOn(joseLema);
      UUID withdrawalId = withdrawal.transactionId();
      givenStoredTransaction(withdrawal, joseLema);
      givenSnapshot(joseLemaInactiveSnapshot());
      CorrectTransactionCommand command =
          new CorrectTransactionCommand(withdrawalId, JOSE_LEMA_CORRECTED_WITHDRAWAL);

      CustomerInactiveException exception =
          catchThrowableOfType(
              CustomerInactiveException.class, () -> transactionService.correct(command));

      assertThat(exception.errorCode()).isEqualTo(CUSTOMER_INACTIVE_CODE);
      assertThat(exception.messageArguments()).containsExactly(JOSE_LEMA_ID.toString());
      assertThat(withdrawal.status()).isEqualTo(TransactionStatus.POSTED);
      assertThat(joseLema.availableBalance())
          .isEqualByComparingTo(JOSE_LEMA_BALANCE_AFTER_WITHDRAWAL);
      assertNothingSaved();
    }

    @Test
    void correctPropagatesInsufficientFundsLeavingReversalRollbackToTransactionalBoundary() {
      Account juanOsorio = juanOsorioSavings();
      Transaction deposit = juanOsorio.apply(JUAN_OSORIO_DEPOSIT, PREVIOUS_MOVEMENT_TIME);
      UUID depositId = deposit.transactionId();
      givenStoredTransaction(deposit, juanOsorio);
      givenSnapshot(activeSnapshotOf(JUAN_OSORIO_ID, JUAN_OSORIO_NAME));
      CorrectTransactionCommand command =
          new CorrectTransactionCommand(depositId, JUAN_OSORIO_UNCOVERED_WITHDRAWAL);

      InsufficientFundsException exception =
          catchThrowableOfType(
              InsufficientFundsException.class, () -> transactionService.correct(command));

      assertThat(exception.errorCode()).isEqualTo(INSUFFICIENT_FUNDS_CODE);
      verify(transactionRepository).save(savedTransaction.capture());
      assertPosting(
          savedTransaction.getValue(),
          TransactionType.REVERSAL,
          JUAN_OSORIO_DEPOSIT_REFUND,
          BigDecimal.ZERO);
      verify(accountRepository, never()).save(any());
    }

    @Test
    void correctShouldFailWhenOriginalTransactionDoesNotExist() {
      when(transactionRepository.findAccountNumberOf(UNKNOWN_TRANSACTION_ID))
          .thenReturn(Optional.empty());
      CorrectTransactionCommand command =
          new CorrectTransactionCommand(UNKNOWN_TRANSACTION_ID, JOSE_LEMA_CORRECTED_WITHDRAWAL);

      TransactionNotFoundException exception =
          catchThrowableOfType(
              TransactionNotFoundException.class, () -> transactionService.correct(command));

      assertTransactionNotFound(exception);
      verifyNoInteractions(accountRepository, customerSnapshotRepository);
      verify(transactionRepository, never()).save(any());
    }
  }

  @Nested
  class Get {

    @Test
    void getReturnsStoredTransactionWithoutLockingAccountOrConsultingCustomer() {
      Transaction withdrawal = joseLemaWithdrawalOn(joseLemaSavings());
      when(transactionRepository.findByTransactionId(withdrawal.transactionId()))
          .thenReturn(Optional.of(withdrawal));

      Transaction found = transactionService.get(withdrawal.transactionId());

      assertThat(found).isSameAs(withdrawal);
      verifyNoInteractions(accountRepository, customerSnapshotRepository);
    }

    @Test
    void getShouldFailWhenTransactionDoesNotExist() {
      when(transactionRepository.findByTransactionId(UNKNOWN_TRANSACTION_ID))
          .thenReturn(Optional.empty());

      TransactionNotFoundException exception =
          catchThrowableOfType(
              TransactionNotFoundException.class,
              () -> transactionService.get(UNKNOWN_TRANSACTION_ID));

      assertTransactionNotFound(exception);
    }
  }

  @Nested
  class Listing {

    @Test
    void listDelegatesTheSamePageableAndReturnsTheRepositoryPage() {
      Pageable firstPage = PageRequest.of(FIRST_PAGE, PAGE_SIZE);
      Page<Transaction> page = new PageImpl<>(List.of(joseLemaWithdrawalOn(joseLemaSavings())));
      when(transactionRepository.findAll(same(firstPage))).thenReturn(page);

      Page<Transaction> listed = transactionService.list(firstPage);

      assertThat(listed).isSameAs(page);
    }

    @Test
    void listByAccountDelegatesAccountNumberAndTheSamePageable() {
      Pageable firstPage = PageRequest.of(FIRST_PAGE, PAGE_SIZE);
      Page<Transaction> page = new PageImpl<>(List.of(joseLemaWithdrawalOn(joseLemaSavings())));
      when(transactionRepository.findAllByAccountNumber(
              eq(JOSE_LEMA_SAVINGS_NUMBER), same(firstPage)))
          .thenReturn(page);

      Page<Transaction> listed =
          transactionService.listByAccount(JOSE_LEMA_SAVINGS_NUMBER, firstPage);

      assertThat(listed).isSameAs(page);
    }
  }

  private void givenLockedAccount(Account account) {
    when(accountRepository.findLockedByAccountNumber(account.accountNumber()))
        .thenReturn(Optional.of(account));
  }

  private void givenSnapshot(CustomerSnapshot snapshot) {
    when(customerSnapshotRepository.findById(snapshot.customerId()))
        .thenReturn(Optional.of(snapshot));
  }

  private void givenStoredTransaction(Transaction transaction, Account account) {
    when(transactionRepository.findAccountNumberOf(transaction.transactionId()))
        .thenReturn(Optional.of(account.accountNumber()));
    givenLockedAccount(account);
    when(transactionRepository.findByTransactionId(transaction.transactionId()))
        .thenReturn(Optional.of(transaction));
  }

  private void assertNothingSaved() {
    verify(accountRepository, never()).save(any());
    verify(transactionRepository, never()).save(any());
  }

  private static void assertPosting(
      Transaction posting, TransactionType type, BigDecimal amount, BigDecimal balanceAfter) {
    assertThat(posting.type()).isEqualTo(type);
    assertThat(posting.amount()).isEqualByComparingTo(amount).hasScaleOf(MONEY_SCALE);
    assertThat(posting.balanceAfter()).isEqualByComparingTo(balanceAfter).hasScaleOf(MONEY_SCALE);
    assertThat(posting.occurredAt()).isEqualTo(OCCURRED_AT_IN_MICROS);
  }

  private static void assertTransactionNotFound(TransactionNotFoundException exception) {
    assertThat(exception.errorCode()).isEqualTo(TRANSACTION_NOT_FOUND_CODE);
    assertThat(exception.messageArguments()).containsExactly(UNKNOWN_TRANSACTION_ID.toString());
  }

  private static Account joseLemaSavings() {
    return Account.open(
        JOSE_LEMA_SAVINGS_NUMBER, AccountType.SAVINGS, JOSE_LEMA_INITIAL_BALANCE, JOSE_LEMA_ID);
  }

  private static Account juanOsorioSavings() {
    return Account.open(
        JUAN_OSORIO_SAVINGS_NUMBER, AccountType.SAVINGS, BigDecimal.ZERO, JUAN_OSORIO_ID);
  }

  private static Transaction joseLemaWithdrawalOn(Account joseLema) {
    return joseLema.apply(JOSE_LEMA_WITHDRAWAL, PREVIOUS_MOVEMENT_TIME);
  }

  private static CustomerSnapshot activeSnapshotOf(UUID customerId, String name) {
    return CustomerSnapshot.capture(
        new CustomerRevision(customerId, CREATED_VERSION, name, true, CREATED_EVENT_ID),
        SYNCHRONIZED_AT);
  }

  private static CustomerSnapshot joseLemaInactiveSnapshot() {
    return CustomerSnapshot.capture(
        new CustomerRevision(
            JOSE_LEMA_ID, DEACTIVATED_VERSION, JOSE_LEMA_NAME, false, DEACTIVATED_EVENT_ID),
        SYNCHRONIZED_AT);
  }
}
