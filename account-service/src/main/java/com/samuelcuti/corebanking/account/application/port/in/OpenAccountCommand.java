package com.samuelcuti.corebanking.account.application.port.in;

import com.samuelcuti.corebanking.account.domain.model.AccountType;
import java.math.BigDecimal;
import java.util.UUID;

public record OpenAccountCommand(
    String accountNumber, AccountType type, BigDecimal initialBalance, UUID customerId) {}
