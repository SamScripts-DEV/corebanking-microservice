package com.samuelcuti.corebanking.account.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.samuelcuti.corebanking.account.application.port.in.OpenAccountCommand;
import com.samuelcuti.corebanking.account.application.port.in.ReplaceAccountCommand;
import com.samuelcuti.corebanking.account.application.port.in.UpdateAccountCommand;
import com.samuelcuti.corebanking.account.domain.model.Account;
import com.samuelcuti.corebanking.account.domain.model.AccountType;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AccountWebMapperTest {

  private static final UUID JOSE_LEMA_ID = UUID.fromString("9a3e5c1b-7d2f-4b8a-a6e4-2c1f0d9b7e35");
  private static final UUID MARIANELA_MONTALVO_ID =
      UUID.fromString("5c2d8e4f-1a3b-4c6d-9e8f-7a1b2c3d4e5f");
  private static final UUID JUAN_OSORIO_ID =
      UUID.fromString("8f1c3a7e-2b9d-4e6f-a1c5-7d3b9e2f4a68");
  private static final String JOSE_LEMA_SAVINGS_NUMBER = "478758";
  private static final String MARIANELA_MONTALVO_CHECKING_NUMBER = "225487";
  private static final String JUAN_OSORIO_SAVINGS_NUMBER = "495878";
  private static final String AHORRO = "Ahorro";
  private static final String AHORROS = "Ahorros";
  private static final String CORRIENTE = "Corriente";
  private static final BigDecimal JOSE_LEMA_INITIAL_BALANCE = new BigDecimal("2000");
  private static final BigDecimal MARIANELA_MONTALVO_INITIAL_BALANCE = new BigDecimal("100");
  private static final BigDecimal REPLACED_INITIAL_BALANCE = new BigDecimal("1000");

  @Test
  void toOpenCommandTranslatesAhorroToSavingsAndCopiesEveryField() {
    AccountRequest joseLema =
        new AccountRequest(
            JOSE_LEMA_SAVINGS_NUMBER, AHORRO, JOSE_LEMA_INITIAL_BALANCE, JOSE_LEMA_ID);

    OpenAccountCommand command = AccountWebMapper.toOpenCommand(joseLema);

    assertSameValues(
        command,
        new OpenAccountCommand(
            JOSE_LEMA_SAVINGS_NUMBER,
            AccountType.SAVINGS,
            JOSE_LEMA_INITIAL_BALANCE,
            JOSE_LEMA_ID));
  }

  @Test
  void toReplaceCommandTakesAccountNumberFromPathAndTranslatesCorrienteToChecking() {
    AccountReplaceRequest replacement =
        new AccountReplaceRequest(CORRIENTE, REPLACED_INITIAL_BALANCE);

    ReplaceAccountCommand command =
        AccountWebMapper.toReplaceCommand(JOSE_LEMA_SAVINGS_NUMBER, replacement);

    assertSameValues(
        command,
        new ReplaceAccountCommand(
            JOSE_LEMA_SAVINGS_NUMBER, AccountType.CHECKING, REPLACED_INITIAL_BALANCE));
  }

  @Test
  void toUpdateCommandKeepsAbsentTypeAsNull() {
    AccountPatchRequest balanceOnly = new AccountPatchRequest(null, REPLACED_INITIAL_BALANCE);

    UpdateAccountCommand command =
        AccountWebMapper.toUpdateCommand(JOSE_LEMA_SAVINGS_NUMBER, balanceOnly);

    assertSameValues(
        command,
        new UpdateAccountCommand(JOSE_LEMA_SAVINGS_NUMBER, null, REPLACED_INITIAL_BALANCE));
  }

  @Test
  void toUpdateCommandTranslatesProvidedTypeAndKeepsAbsentBalanceAsNull() {
    AccountPatchRequest typeOnly = new AccountPatchRequest(AHORROS, null);

    UpdateAccountCommand command =
        AccountWebMapper.toUpdateCommand(MARIANELA_MONTALVO_CHECKING_NUMBER, typeOnly);

    assertSameValues(
        command,
        new UpdateAccountCommand(MARIANELA_MONTALVO_CHECKING_NUMBER, AccountType.SAVINGS, null));
  }

  @Test
  void toResponseExposesBalancesAndOwnerOfActiveAccount() {
    Account marianelaMontalvo =
        Account.open(
            MARIANELA_MONTALVO_CHECKING_NUMBER,
            AccountType.CHECKING,
            MARIANELA_MONTALVO_INITIAL_BALANCE,
            MARIANELA_MONTALVO_ID);

    AccountResponse response = AccountWebMapper.toResponse(marianelaMontalvo);

    assertSameValues(
        response,
        new AccountResponse(
            MARIANELA_MONTALVO_CHECKING_NUMBER,
            AccountType.CHECKING,
            MARIANELA_MONTALVO_INITIAL_BALANCE,
            MARIANELA_MONTALVO_INITIAL_BALANCE,
            MARIANELA_MONTALVO_ID,
            true));
  }

  @Test
  void toResponseReflectsDeactivatedAccount() {
    Account juanOsorio =
        Account.open(
            JUAN_OSORIO_SAVINGS_NUMBER, AccountType.SAVINGS, BigDecimal.ZERO, JUAN_OSORIO_ID);
    juanOsorio.deactivate();

    AccountResponse response = AccountWebMapper.toResponse(juanOsorio);

    assertThat(response.accountNumber()).isEqualTo(JUAN_OSORIO_SAVINGS_NUMBER);
    assertThat(response.active()).isFalse();
  }

  private static void assertSameValues(Object actual, Object expected) {
    assertThat(actual)
        .usingRecursiveComparison()
        .withComparatorForType(BigDecimal::compareTo, BigDecimal.class)
        .isEqualTo(expected);
  }
}
