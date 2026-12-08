package com.samuelcuti.corebanking.account.application.port.out;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import com.samuelcuti.corebanking.account.domain.model.AccountType;
import com.samuelcuti.corebanking.account.domain.model.TransactionStatus;
import com.samuelcuti.corebanking.account.domain.model.TransactionType;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class StatementAccountTest {

  private static final String MARIANELA_MONTALVO_CHECKING_NUMBER = "225487";
  private static final BigDecimal MARIANELA_MONTALVO_INITIAL_BALANCE = new BigDecimal("100");
  private static final BigDecimal DEPOSIT_OF_600 = new BigDecimal("600");
  private static final BigDecimal BALANCE_AFTER_600_DEPOSIT = new BigDecimal("700");
  private static final UUID DEPOSIT_ID = UUID.fromString("7e4b2c9a-3f1d-4a8e-b5c6-0d2e9f1a7b38");
  private static final Instant DEPOSIT_TIME = Instant.parse("2022-02-11T01:00:00Z");
  private static final int SINGLE_MOVEMENT = 1;

  @Test
  void transactionsDoNotFollowLaterChangesOfTheGivenList() {
    List<StatementTransaction> booked = new ArrayList<>();
    StatementAccount checking = marianelaMontalvoCheckingWith(booked);

    booked.add(depositOf600());

    assertThat(checking.transactions()).isEmpty();
  }

  @Test
  void transactionsCannotBeModifiedThroughTheStatement() {
    StatementAccount checking = marianelaMontalvoCheckingWith(List.of(depositOf600()));

    Throwable thrown = catchThrowable(() -> checking.transactions().clear());

    assertThat(thrown).isInstanceOf(UnsupportedOperationException.class);
    assertThat(checking.transactions()).hasSize(SINGLE_MOVEMENT);
  }

  private static StatementAccount marianelaMontalvoCheckingWith(
      List<StatementTransaction> transactions) {
    return new StatementAccount(
        MARIANELA_MONTALVO_CHECKING_NUMBER,
        AccountType.CHECKING,
        MARIANELA_MONTALVO_INITIAL_BALANCE,
        BALANCE_AFTER_600_DEPOSIT,
        true,
        transactions);
  }

  private static StatementTransaction depositOf600() {
    return new StatementTransaction(
        DEPOSIT_ID,
        TransactionType.DEPOSIT,
        DEPOSIT_OF_600,
        BALANCE_AFTER_600_DEPOSIT,
        DEPOSIT_TIME,
        TransactionStatus.POSTED);
  }
}
