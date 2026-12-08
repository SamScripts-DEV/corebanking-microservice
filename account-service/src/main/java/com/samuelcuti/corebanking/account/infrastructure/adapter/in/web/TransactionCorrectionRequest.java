package com.samuelcuti.corebanking.account.infrastructure.adapter.in.web;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

public record TransactionCorrectionRequest(
    @NotNull
        @NonZero
        @Digits(
            integer = AccountRequest.BALANCE_INTEGER_DIGITS,
            fraction = AccountRequest.BALANCE_FRACTION_DIGITS)
        BigDecimal amount) {}
