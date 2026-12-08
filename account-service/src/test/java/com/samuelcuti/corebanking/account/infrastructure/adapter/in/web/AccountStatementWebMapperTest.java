package com.samuelcuti.corebanking.account.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.samuelcuti.corebanking.account.domain.model.AccountStatement;
import com.samuelcuti.corebanking.account.domain.model.AccountType;
import com.samuelcuti.corebanking.account.domain.model.ReportPeriod;
import com.samuelcuti.corebanking.account.domain.model.StatementAccount;
import com.samuelcuti.corebanking.account.domain.model.StatementTransaction;
import com.samuelcuti.corebanking.account.domain.model.TransactionStatus;
import com.samuelcuti.corebanking.account.domain.model.TransactionType;
import com.samuelcuti.corebanking.account.infrastructure.adapter.in.web.AccountStatementResponse.CustomerResponse;
import com.samuelcuti.corebanking.account.infrastructure.adapter.in.web.AccountStatementResponse.PeriodResponse;
import com.samuelcuti.corebanking.account.infrastructure.adapter.in.web.AccountStatementResponse.StatementAccountResponse;
import com.samuelcuti.corebanking.account.infrastructure.adapter.in.web.AccountStatementResponse.StatementTransactionResponse;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AccountStatementWebMapperTest {

  private static final UUID MARIANELA_MONTALVO_ID =
      UUID.fromString("5c2d8e4f-1a3b-4c6d-9e8f-7a1b2c3d4e5f");
  private static final UUID JOSE_LEMA_ID = UUID.fromString("9a3e5c1b-7d2f-4b8a-a6e4-2c1f0d9b7e35");
  private static final String MARIANELA_MONTALVO_NAME = "Marianela Montalvo";
  private static final String JOSE_LEMA_NAME = "Jose Lema";
  private static final LocalDate PERIOD_FROM = LocalDate.of(2022, 2, 1);
  private static final LocalDate PERIOD_TO = LocalDate.of(2022, 2, 10);
  private static final ReportPeriod DOCUMENT_PERIOD = new ReportPeriod(PERIOD_FROM, PERIOD_TO);
  private static final boolean ACTIVE = true;

  private static final String MARIANELA_MONTALVO_CHECKING_NUMBER = "225487";
  private static final String MARIANELA_MONTALVO_SAVINGS_NUMBER = "496825";
  private static final String JOSE_LEMA_SAVINGS_NUMBER = "478758";
  private static final BigDecimal CHECKING_INITIAL_BALANCE = new BigDecimal("100.00");
  private static final BigDecimal SAVINGS_INITIAL_BALANCE = new BigDecimal("540.00");
  private static final BigDecimal DEPOSIT_OF_600 = new BigDecimal("600.00");
  private static final BigDecimal WITHDRAWAL_OF_540 = new BigDecimal("-540.00");
  private static final BigDecimal BALANCE_AFTER_600_DEPOSIT = new BigDecimal("700.00");
  private static final BigDecimal EMPTIED_BALANCE = new BigDecimal("0.00");
  private static final BigDecimal JOSE_LEMA_INITIAL_BALANCE = new BigDecimal("2000.00");
  private static final BigDecimal JOSE_LEMA_BALANCE_AFTER_575_WITHDRAWAL =
      new BigDecimal("1425.00");

  private static final UUID DEPOSIT_ID = UUID.fromString("7e4b2c9a-3f1d-4a8e-b5c6-0d2e9f1a7b38");
  private static final UUID WITHDRAWAL_ID = UUID.fromString("2c9f4e1a-6b3d-4f8a-9e2c-5d7b1a3f8e64");
  private static final Instant DEPOSIT_TIME = Instant.parse("2022-02-11T01:00:00Z");
  private static final Instant WITHDRAWAL_TIME = Instant.parse("2022-02-08T15:30:00Z");

  @Test
  void toResponseCopiesMarianelaMontalvoCustomerPeriodAccountsAndMovementsInOrder() {
    AccountStatement statement =
        new AccountStatement(
            MARIANELA_MONTALVO_ID,
            MARIANELA_MONTALVO_NAME,
            DOCUMENT_PERIOD,
            List.of(marianelaMontalvoChecking(), marianelaMontalvoSavings()));

    AccountStatementResponse response = AccountStatementWebMapper.toResponse(statement);

    assertSameValues(
        response,
        new AccountStatementResponse(
            new CustomerResponse(MARIANELA_MONTALVO_ID, MARIANELA_MONTALVO_NAME),
            new PeriodResponse(PERIOD_FROM, PERIOD_TO),
            List.of(
                new StatementAccountResponse(
                    MARIANELA_MONTALVO_CHECKING_NUMBER,
                    AccountType.CHECKING,
                    CHECKING_INITIAL_BALANCE,
                    BALANCE_AFTER_600_DEPOSIT,
                    ACTIVE,
                    List.of(
                        new StatementTransactionResponse(
                            DEPOSIT_ID,
                            TransactionType.DEPOSIT,
                            DEPOSIT_OF_600,
                            BALANCE_AFTER_600_DEPOSIT,
                            DEPOSIT_TIME,
                            TransactionStatus.POSTED))),
                new StatementAccountResponse(
                    MARIANELA_MONTALVO_SAVINGS_NUMBER,
                    AccountType.SAVINGS,
                    SAVINGS_INITIAL_BALANCE,
                    EMPTIED_BALANCE,
                    ACTIVE,
                    List.of(
                        new StatementTransactionResponse(
                            WITHDRAWAL_ID,
                            TransactionType.WITHDRAWAL,
                            WITHDRAWAL_OF_540,
                            EMPTIED_BALANCE,
                            WITHDRAWAL_TIME,
                            TransactionStatus.POSTED))))));
  }

  @Test
  void accountWithoutMovementsInPeriodKeepsItsBalancesAndAnEmptyTransactionList() {
    AccountStatement statement =
        new AccountStatement(
            JOSE_LEMA_ID,
            JOSE_LEMA_NAME,
            DOCUMENT_PERIOD,
            List.of(
                new StatementAccount(
                    JOSE_LEMA_SAVINGS_NUMBER,
                    AccountType.SAVINGS,
                    JOSE_LEMA_INITIAL_BALANCE,
                    JOSE_LEMA_BALANCE_AFTER_575_WITHDRAWAL,
                    ACTIVE,
                    List.of())));

    AccountStatementResponse response = AccountStatementWebMapper.toResponse(statement);

    assertSameValues(
        response.accounts(),
        List.of(
            new StatementAccountResponse(
                JOSE_LEMA_SAVINGS_NUMBER,
                AccountType.SAVINGS,
                JOSE_LEMA_INITIAL_BALANCE,
                JOSE_LEMA_BALANCE_AFTER_575_WITHDRAWAL,
                ACTIVE,
                List.of())));
  }

  @Test
  void customerWithoutAccountsKeepsCustomerAndPeriodWithNoAccounts() {
    AccountStatement statement =
        new AccountStatement(
            MARIANELA_MONTALVO_ID, MARIANELA_MONTALVO_NAME, DOCUMENT_PERIOD, List.of());

    AccountStatementResponse response = AccountStatementWebMapper.toResponse(statement);

    assertSameValues(
        response,
        new AccountStatementResponse(
            new CustomerResponse(MARIANELA_MONTALVO_ID, MARIANELA_MONTALVO_NAME),
            new PeriodResponse(PERIOD_FROM, PERIOD_TO),
            List.of()));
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
        EMPTIED_BALANCE,
        ACTIVE,
        List.of(
            new StatementTransaction(
                WITHDRAWAL_ID,
                TransactionType.WITHDRAWAL,
                WITHDRAWAL_OF_540,
                EMPTIED_BALANCE,
                WITHDRAWAL_TIME,
                TransactionStatus.POSTED)));
  }

  private static void assertSameValues(Object actual, Object expected) {
    assertThat(actual)
        .usingRecursiveComparison()
        .withComparatorForType(BigDecimal::compareTo, BigDecimal.class)
        .isEqualTo(expected);
  }
}
