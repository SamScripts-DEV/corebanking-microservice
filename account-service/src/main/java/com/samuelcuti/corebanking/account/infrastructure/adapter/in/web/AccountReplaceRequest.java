package com.samuelcuti.corebanking.account.infrastructure.adapter.in.web;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.math.BigDecimal;

public record AccountReplaceRequest(
    @NotNull @Pattern(regexp = AccountTypeNames.ACCEPTED_NAMES) String type,
    @NotNull
        @DecimalMin(AccountRequest.MINIMUM_INITIAL_BALANCE)
        @Digits(
            integer = AccountRequest.BALANCE_INTEGER_DIGITS,
            fraction = AccountRequest.BALANCE_FRACTION_DIGITS)
        BigDecimal initialBalance) {}
