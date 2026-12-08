package com.samuelcuti.corebanking.account.application.port.in;

import com.samuelcuti.corebanking.account.domain.model.AccountType;
import java.math.BigDecimal;

public record UpdateAccountCommand(
    String accountNumber, AccountType type, BigDecimal initialBalance) {}
