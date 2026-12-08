package com.samuelcuti.corebanking.account.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AccountStatementTest {

  private static final UUID MARIANELA_MONTALVO_ID =
      UUID.fromString("5c2d8e4f-1a3b-4c6d-9e8f-7a1b2c3d4e5f");
  private static final String MARIANELA_MONTALVO_NAME = "Marianela Montalvo";
  private static final LocalDate PERIOD_FROM = LocalDate.parse("2022-02-01");
  private static final LocalDate PERIOD_TO = LocalDate.parse("2022-02-10");
  private static final String MARIANELA_MONTALVO_CHECKING_NUMBER = "225487";
  private static final BigDecimal MARIANELA_MONTALVO_INITIAL_BALANCE = new BigDecimal("100");
  private static final BigDecimal BALANCE_AFTER_600_DEPOSIT = new BigDecimal("700");
  private static final boolean ACTIVE = true;
  private static final int SINGLE_ACCOUNT = 1;

  @Test
  void accountsDoNotFollowLaterChangesOfTheGivenList() {
    List<StatementAccount> held = new ArrayList<>();
    AccountStatement statement = marianelaMontalvoStatementWith(held);

    held.add(marianelaMontalvoChecking());

    assertThat(statement.accounts()).isEmpty();
  }

  @Test
  void accountsCannotBeModifiedThroughTheStatement() {
    AccountStatement statement =
        marianelaMontalvoStatementWith(List.of(marianelaMontalvoChecking()));

    Throwable thrown = catchThrowable(() -> statement.accounts().clear());

    assertThat(thrown).isInstanceOf(UnsupportedOperationException.class);
    assertThat(statement.accounts()).hasSize(SINGLE_ACCOUNT);
  }

  private static AccountStatement marianelaMontalvoStatementWith(List<StatementAccount> accounts) {
    return new AccountStatement(
        MARIANELA_MONTALVO_ID,
        MARIANELA_MONTALVO_NAME,
        new ReportPeriod(PERIOD_FROM, PERIOD_TO),
        accounts);
  }

  private static StatementAccount marianelaMontalvoChecking() {
    return new StatementAccount(
        MARIANELA_MONTALVO_CHECKING_NUMBER,
        AccountType.CHECKING,
        MARIANELA_MONTALVO_INITIAL_BALANCE,
        BALANCE_AFTER_600_DEPOSIT,
        ACTIVE,
        List.of());
  }
}
