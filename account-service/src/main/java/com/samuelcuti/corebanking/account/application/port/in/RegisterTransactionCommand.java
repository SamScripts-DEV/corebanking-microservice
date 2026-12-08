package com.samuelcuti.corebanking.account.application.port.in;

import java.math.BigDecimal;

public record RegisterTransactionCommand(String accountNumber, BigDecimal amount) {}
