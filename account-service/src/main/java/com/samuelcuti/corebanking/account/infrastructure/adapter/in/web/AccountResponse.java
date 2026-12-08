package com.samuelcuti.corebanking.account.infrastructure.adapter.in.web;

import com.samuelcuti.corebanking.account.domain.model.AccountType;
import java.math.BigDecimal;
import java.util.UUID;

public record AccountResponse(
    String accountNumber,
    AccountType type,
    BigDecimal initialBalance,
    BigDecimal availableBalance,
    UUID customerId,
    boolean active) {}
