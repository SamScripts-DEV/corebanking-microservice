package com.samuelcuti.corebanking.account.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.samuelcuti.corebanking.account.application.port.out.AccountStatementRepository;
import com.samuelcuti.corebanking.account.application.port.out.CustomerSnapshotRepository;
import com.samuelcuti.corebanking.account.domain.exception.CustomerNotFoundException;
import com.samuelcuti.corebanking.account.domain.model.AccountStatement;
import com.samuelcuti.corebanking.account.domain.model.AccountType;
import com.samuelcuti.corebanking.account.domain.model.CustomerRevision;
import com.samuelcuti.corebanking.account.domain.model.CustomerSnapshot;
import com.samuelcuti.corebanking.account.domain.model.ReportPeriod;
import com.samuelcuti.corebanking.account.domain.model.StatementAccount;
import com.samuelcuti.corebanking.account.domain.model.StatementTransaction;
import com.samuelcuti.corebanking.account.domain.model.TransactionStatus;
import com.samuelcuti.corebanking.account.domain.model.TransactionType;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AccountStatementServiceTest {

  private static final UUID MARIANELA_MONTALVO_ID =
      UUID.fromString("5c2d8e4f-1a3b-4c6d-9e8f-7a1b2c3d4e5f");
  private static final UUID JOSE_LEMA_ID = UUID.fromString("9a3e5c1b-7d2f-4b8a-a6e4-2c1f0d9b7e35");
  private static final String MARIANELA_MONTALVO_NAME = "Marianela Montalvo";
  private static final UUID CREATED_EVENT_ID =
      UUID.fromString("0b8e4c3a-9d2f-4a61-8e57-1c6f2a9d3b40");
  private static final UUID DEACTIVATED_EVENT_ID =
      UUID.fromString("1d7e9f2a-4b6c-4d8e-a0f1-3b5c7d9e2f16");
  private static final long CREATED_VERSION = 1L;
  private static final long DEACTIVATED_VERSION = 2L;
  private static final boolean ACTIVE = true;
  private static final boolean INACTIVE = false;
  private static final Instant SYNCHRONIZED_AT = Instant.parse("2022-02-01T13:00:00Z");
  private static final LocalDate PERIOD_FROM = LocalDate.parse("2022-02-01");
  private static final LocalDate PERIOD_TO = LocalDate.parse("2022-02-10");
  private static final ReportPeriod DOCUMENT_PERIOD = new ReportPeriod(PERIOD_FROM, PERIOD_TO);
  private static final String MARIANELA_MONTALVO_CHECKING_NUMBER = "225487";
  private static final String MARIANELA_MONTALVO_SAVINGS_NUMBER = "496825";
  private static final BigDecimal CHECKING_INITIAL_BALANCE = new BigDecimal("100");
  private static final BigDecimal SAVINGS_INITIAL_BALANCE = new BigDecimal("540");
  private static final BigDecimal DEPOSIT_OF_600 = new BigDecimal("600");
  private static final BigDecimal WITHDRAWAL_OF_540 = new BigDecimal("-540");
  private static final BigDecimal BALANCE_AFTER_600_DEPOSIT = new BigDecimal("700");
  private static final UUID DEPOSIT_ID = UUID.fromString("7e4b2c9a-3f1d-4a8e-b5c6-0d2e9f1a7b38");
  private static final UUID WITHDRAWAL_ID = UUID.fromString("2c9f4e1a-6b3d-4f8a-9e2c-5d7b1a3f8e64");
  private static final Instant DEPOSIT_TIME = Instant.parse("2022-02-11T01:00:00Z");
  private static final Instant WITHDRAWAL_TIME = Instant.parse("2022-02-08T15:30:00Z");
  private static final String CUSTOMER_NOT_FOUND_CODE = "CUSTOMER_NOT_FOUND";

  @Mock private CustomerSnapshotRepository customerSnapshotRepository;
  @Mock private AccountStatementRepository accountStatementRepository;

  private AccountStatementService accountStatementService;

  @BeforeEach
  void createService() {
    accountStatementService =
        new AccountStatementService(customerSnapshotRepository, accountStatementRepository);
  }

  @Test
  void statementOfMarianelaMontalvoCarriesSnapshotNameAndHerAccountsForTheRequestedPeriod() {
    StatementAccount checking = marianelaMontalvoChecking();
    StatementAccount savings = marianelaMontalvoSavings();
    when(customerSnapshotRepository.findById(MARIANELA_MONTALVO_ID))
        .thenReturn(Optional.of(activeMarianelaMontalvo()));
    when(accountStatementRepository.findAccountsOf(
            eq(MARIANELA_MONTALVO_ID), same(DOCUMENT_PERIOD)))
        .thenReturn(List.of(checking, savings));

    AccountStatement statement =
        accountStatementService.generate(MARIANELA_MONTALVO_ID, DOCUMENT_PERIOD);

    assertThat(statement.customerId()).isEqualTo(MARIANELA_MONTALVO_ID);
    assertThat(statement.customerName()).isEqualTo(MARIANELA_MONTALVO_NAME);
    assertThat(statement.period()).isSameAs(DOCUMENT_PERIOD);
    assertThat(statement.accounts())
        .satisfiesExactly(
            reportedChecking -> assertThat(reportedChecking).isSameAs(checking),
            reportedSavings -> assertThat(reportedSavings).isSameAs(savings));
  }

  @Test
  void generateShouldFailWithCustomerNotFoundWithoutReadingAccountsWhenSnapshotIsMissing() {
    when(customerSnapshotRepository.findById(JOSE_LEMA_ID)).thenReturn(Optional.empty());

    CustomerNotFoundException exception =
        catchThrowableOfType(
            CustomerNotFoundException.class,
            () -> accountStatementService.generate(JOSE_LEMA_ID, DOCUMENT_PERIOD));

    assertThat(exception.errorCode()).isEqualTo(CUSTOMER_NOT_FOUND_CODE);
    assertThat(exception.messageArguments()).containsExactly(JOSE_LEMA_ID.toString());
    verifyNoInteractions(accountStatementRepository);
  }

  @Test
  void deactivatedCustomerStillGetsStatementOfExistingAccounts() {
    StatementAccount checking = marianelaMontalvoChecking();
    when(customerSnapshotRepository.findById(MARIANELA_MONTALVO_ID))
        .thenReturn(Optional.of(deactivatedMarianelaMontalvo()));
    when(accountStatementRepository.findAccountsOf(MARIANELA_MONTALVO_ID, DOCUMENT_PERIOD))
        .thenReturn(List.of(checking));

    AccountStatement statement =
        accountStatementService.generate(MARIANELA_MONTALVO_ID, DOCUMENT_PERIOD);

    assertThat(statement.customerName()).isEqualTo(MARIANELA_MONTALVO_NAME);
    assertThat(statement.accounts()).containsExactly(checking);
  }

  @Test
  void customerWithoutAccountsGetsStatementWithNoAccounts() {
    when(customerSnapshotRepository.findById(MARIANELA_MONTALVO_ID))
        .thenReturn(Optional.of(activeMarianelaMontalvo()));
    when(accountStatementRepository.findAccountsOf(MARIANELA_MONTALVO_ID, DOCUMENT_PERIOD))
        .thenReturn(List.of());

    AccountStatement statement =
        accountStatementService.generate(MARIANELA_MONTALVO_ID, DOCUMENT_PERIOD);

    assertThat(statement.customerId()).isEqualTo(MARIANELA_MONTALVO_ID);
    assertThat(statement.accounts()).isEmpty();
  }

  private static CustomerSnapshot activeMarianelaMontalvo() {
    return CustomerSnapshot.capture(
        new CustomerRevision(
            MARIANELA_MONTALVO_ID,
            CREATED_VERSION,
            MARIANELA_MONTALVO_NAME,
            ACTIVE,
            CREATED_EVENT_ID),
        SYNCHRONIZED_AT);
  }

  private static CustomerSnapshot deactivatedMarianelaMontalvo() {
    return CustomerSnapshot.capture(
        new CustomerRevision(
            MARIANELA_MONTALVO_ID,
            DEACTIVATED_VERSION,
            MARIANELA_MONTALVO_NAME,
            INACTIVE,
            DEACTIVATED_EVENT_ID),
        SYNCHRONIZED_AT);
  }

  private static StatementAccount marianelaMontalvoChecking() {
    return new StatementAccount(
        MARIANELA_MONTALVO_CHECKING_NUMBER,
        AccountType.CHECKING,
        CHECKING_INITIAL_BALANCE,
        BALANCE_AFTER_600_DEPOSIT,
        ACTIVE,
        List.of(
            new StatementTransaction(
                DEPOSIT_ID,
                TransactionType.DEPOSIT,
                DEPOSIT_OF_600,
                BALANCE_AFTER_600_DEPOSIT,
                DEPOSIT_TIME,
                TransactionStatus.POSTED)));
  }

  private static StatementAccount marianelaMontalvoSavings() {
    return new StatementAccount(
        MARIANELA_MONTALVO_SAVINGS_NUMBER,
        AccountType.SAVINGS,
        SAVINGS_INITIAL_BALANCE,
        BigDecimal.ZERO,
        ACTIVE,
        List.of(
            new StatementTransaction(
                WITHDRAWAL_ID,
                TransactionType.WITHDRAWAL,
                WITHDRAWAL_OF_540,
                BigDecimal.ZERO,
                WITHDRAWAL_TIME,
                TransactionStatus.POSTED)));
  }
}
