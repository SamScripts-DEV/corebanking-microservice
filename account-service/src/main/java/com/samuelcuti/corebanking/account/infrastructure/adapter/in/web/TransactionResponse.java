package com.samuelcuti.corebanking.account.infrastructure.adapter.in.web;

import com.samuelcuti.corebanking.account.domain.model.TransactionStatus;
import com.samuelcuti.corebanking.account.domain.model.TransactionType;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record TransactionResponse(
    UUID transactionId,
    String accountNumber,
    TransactionType type,
    BigDecimal amount,
    BigDecimal balanceAfter,
    Instant occurredAt,
    TransactionStatus status) {}
