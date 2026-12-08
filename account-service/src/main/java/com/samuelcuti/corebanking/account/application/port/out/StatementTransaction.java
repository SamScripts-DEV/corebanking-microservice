package com.samuelcuti.corebanking.account.application.port.out;

import com.samuelcuti.corebanking.account.domain.model.TransactionStatus;
import com.samuelcuti.corebanking.account.domain.model.TransactionType;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record StatementTransaction(
    UUID transactionId,
    TransactionType type,
    BigDecimal amount,
    BigDecimal balanceAfter,
    Instant occurredAt,
    TransactionStatus status) {}
