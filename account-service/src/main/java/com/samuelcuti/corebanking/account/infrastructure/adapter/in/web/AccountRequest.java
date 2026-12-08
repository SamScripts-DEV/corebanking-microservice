package com.samuelcuti.corebanking.account.infrastructure.adapter.in.web;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.math.BigDecimal;
import java.util.UUID;

public record AccountRequest(
    @NotNull @Pattern(regexp = AccountRequest.ACCOUNT_NUMBER_PATTERN) String accountNumber,
    @NotNull @Pattern(regexp = AccountTypeNames.ACCEPTED_NAMES) String type,
    @NotNull
        @DecimalMin(AccountRequest.MINIMUM_INITIAL_BALANCE)
        @Digits(
            integer = AccountRequest.BALANCE_INTEGER_DIGITS,
            fraction = AccountRequest.BALANCE_FRACTION_DIGITS)
        BigDecimal initialBalance,
    @NotNull UUID customerId) {

  static final String ACCOUNT_NUMBER_PATTERN = "^\\d{6,10}$";
  static final String MINIMUM_INITIAL_BALANCE = "0.00";
  static final int BALANCE_INTEGER_DIGITS = 13;
  static final int BALANCE_FRACTION_DIGITS = 2;
}
