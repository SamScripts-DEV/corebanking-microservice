package com.samuelcuti.corebanking.account.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.samuelcuti.corebanking.account.application.port.in.CorrectTransactionCommand;
import com.samuelcuti.corebanking.account.application.port.in.RegisterTransactionCommand;
import com.samuelcuti.corebanking.account.domain.model.Account;
import com.samuelcuti.corebanking.account.domain.model.AccountType;
import com.samuelcuti.corebanking.account.domain.model.Transaction;
import com.samuelcuti.corebanking.account.domain.model.TransactionStatus;
import com.samuelcuti.corebanking.account.domain.model.TransactionType;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class TransactionWebMapperTest {

  private static final UUID JOSE_LEMA_ID = UUID.fromString("9a3e5c1b-7d2f-4b8a-a6e4-2c1f0d9b7e35");
  private static final UUID MARIANELA_MONTALVO_ID =
      UUID.fromString("5c2d8e4f-1a3b-4c6d-9e8f-7a1b2c3d4e5f");
  private static final UUID JOSE_LEMA_WITHDRAWAL_ID =
      UUID.fromString("6d2b8f4e-3a1c-4e7d-9b5f-2c8a1e6d4f90");
  private static final String JOSE_LEMA_SAVINGS_NUMBER = "478758";
  private static final String MARIANELA_MONTALVO_CHECKING_NUMBER = "225487";
  private static final BigDecimal JOSE_LEMA_INITIAL_BALANCE = new BigDecimal("2000");
  private static final BigDecimal MARIANELA_MONTALVO_INITIAL_BALANCE = new BigDecimal("100");
  private static final BigDecimal WITHDRAWAL_OF_575 = new BigDecimal("-575");
  private static final BigDecimal REFUND_OF_575 = new BigDecimal("575");
  private static final BigDecimal CORRECTED_WITHDRAWAL_OF_500 = new BigDecimal("-500");
  private static final BigDecimal DEPOSIT_OF_600 = new BigDecimal("600");
  private static final BigDecimal MARIANELA_MONTALVO_BALANCE_AFTER_DEPOSIT = new BigDecimal("700");
  private static final Instant MARIANELA_MONTALVO_DEPOSIT_TIME =
      Instant.parse("2026-02-09T09:15:30Z");
  private static final Instant JOSE_LEMA_WITHDRAWAL_TIME = Instant.parse("2026-02-10T14:30:00Z");
  private static final Instant JOSE_LEMA_REVERSAL_TIME = Instant.parse("2026-02-10T14:45:00Z");

  @Test
  void toRegisterCommandKeepsAccountNumberAndSignedAmount() {
    TransactionRequest joseLemaWithdrawal =
        new TransactionRequest(JOSE_LEMA_SAVINGS_NUMBER, WITHDRAWAL_OF_575);

    RegisterTransactionCommand command = TransactionWebMapper.toRegisterCommand(joseLemaWithdrawal);

    assertSameValues(
        command, new RegisterTransactionCommand(JOSE_LEMA_SAVINGS_NUMBER, WITHDRAWAL_OF_575));
  }

  @Test
  void toCorrectCommandTakesTransactionIdFromPath() {
    TransactionCorrectionRequest correction =
        new TransactionCorrectionRequest(CORRECTED_WITHDRAWAL_OF_500);

    CorrectTransactionCommand command =
        TransactionWebMapper.toCorrectCommand(JOSE_LEMA_WITHDRAWAL_ID, correction);

    assertSameValues(
        command,
        new CorrectTransactionCommand(JOSE_LEMA_WITHDRAWAL_ID, CORRECTED_WITHDRAWAL_OF_500));
  }

  @Test
  void toResponseExposesEveryPublicFieldOfMarianelaMontalvoDeposit() {
    Account marianelaMontalvo =
        Account.open(
            MARIANELA_MONTALVO_CHECKING_NUMBER,
            AccountType.CHECKING,
            MARIANELA_MONTALVO_INITIAL_BALANCE,
            MARIANELA_MONTALVO_ID);
    Transaction deposit = marianelaMontalvo.apply(DEPOSIT_OF_600, MARIANELA_MONTALVO_DEPOSIT_TIME);

    TransactionResponse response = TransactionWebMapper.toResponse(deposit);

    assertSameValues(
        response,
        new TransactionResponse(
            deposit.transactionId(),
            MARIANELA_MONTALVO_CHECKING_NUMBER,
            TransactionType.DEPOSIT,
            DEPOSIT_OF_600,
            MARIANELA_MONTALVO_BALANCE_AFTER_DEPOSIT,
            MARIANELA_MONTALVO_DEPOSIT_TIME,
            TransactionStatus.POSTED));
  }

  @Test
  void toResponseShowsPostedCompensationAndReversedOriginal() {
    Account joseLema =
        Account.open(
            JOSE_LEMA_SAVINGS_NUMBER, AccountType.SAVINGS, JOSE_LEMA_INITIAL_BALANCE, JOSE_LEMA_ID);
    Transaction withdrawal = joseLema.apply(WITHDRAWAL_OF_575, JOSE_LEMA_WITHDRAWAL_TIME);
    Transaction reversal = joseLema.reverse(withdrawal, JOSE_LEMA_REVERSAL_TIME);

    TransactionResponse originalResponse = TransactionWebMapper.toResponse(withdrawal);
    TransactionResponse reversalResponse = TransactionWebMapper.toResponse(reversal);

    assertThat(originalResponse.status()).isEqualTo(TransactionStatus.REVERSED);
    assertSameValues(
        reversalResponse,
        new TransactionResponse(
            reversal.transactionId(),
            JOSE_LEMA_SAVINGS_NUMBER,
            TransactionType.REVERSAL,
            REFUND_OF_575,
            JOSE_LEMA_INITIAL_BALANCE,
            JOSE_LEMA_REVERSAL_TIME,
            TransactionStatus.POSTED));
  }

  private static void assertSameValues(Object actual, Object expected) {
    assertThat(actual)
        .usingRecursiveComparison()
        .withComparatorForType(BigDecimal::compareTo, BigDecimal.class)
        .isEqualTo(expected);
  }
}
