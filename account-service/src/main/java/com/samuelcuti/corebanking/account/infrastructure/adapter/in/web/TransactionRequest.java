package com.samuelcuti.corebanking.account.infrastructure.adapter.in.web;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.math.BigDecimal;

public record TransactionRequest(
    @NotNull @Pattern(regexp = AccountRequest.ACCOUNT_NUMBER_PATTERN) String accountNumber,
    @NotNull
        @NonZero
        @Digits(
            integer = AccountRequest.BALANCE_INTEGER_DIGITS,
            fraction = AccountRequest.BALANCE_FRACTION_DIGITS)
        BigDecimal amount) {}
