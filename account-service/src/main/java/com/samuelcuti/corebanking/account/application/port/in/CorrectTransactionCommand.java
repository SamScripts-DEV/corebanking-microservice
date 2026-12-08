package com.samuelcuti.corebanking.account.application.port.in;

import java.math.BigDecimal;
import java.util.UUID;

public record CorrectTransactionCommand(UUID transactionId, BigDecimal amount) {}
