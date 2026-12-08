package com.samuelcuti.corebanking.account.domain.model;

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
