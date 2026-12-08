package com.samuelcuti.corebanking.account.domain.model;

import com.samuelcuti.corebanking.account.domain.exception.TransactionAlreadyReversedException;
import com.samuelcuti.corebanking.account.domain.exception.TransactionNotReversibleException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "account_transaction")
public class Transaction {

  private static final int TYPE_MAX_LENGTH = 10;
  private static final int STATUS_MAX_LENGTH = 8;
  private static final String MISSING_OCCURRED_AT_MESSAGE = "Transaction time is required";

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "transaction_id", nullable = false, updatable = false, unique = true)
  private UUID transactionId;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "account_id", nullable = false, updatable = false)
  private Account account;

  @Enumerated(EnumType.STRING)
  @Column(name = "type", nullable = false, updatable = false, length = TYPE_MAX_LENGTH)
  private TransactionType type;

  @Column(
      name = "amount",
      nullable = false,
      updatable = false,
      precision = Account.MONEY_PRECISION,
      scale = Account.MONEY_SCALE)
  private BigDecimal amount;

  @Column(
      name = "balance_after",
      nullable = false,
      updatable = false,
      precision = Account.MONEY_PRECISION,
      scale = Account.MONEY_SCALE)
  private BigDecimal balanceAfter;

  @Column(name = "occurred_at", nullable = false, updatable = false)
  private Instant occurredAt;

  @Enumerated(EnumType.STRING)
  @Column(name = "status", nullable = false, length = STATUS_MAX_LENGTH)
  private TransactionStatus status;

  @OneToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "reversal_of", updatable = false, unique = true)
  private Transaction reversalOf;

  protected Transaction() {}

  private Transaction(
      Account account,
      TransactionType type,
      BigDecimal amount,
      BigDecimal balanceAfter,
      Instant occurredAt,
      Transaction reversalOf) {
    this.transactionId = UUID.randomUUID();
    this.account = account;
    this.type = type;
    this.amount = amount;
    this.balanceAfter = balanceAfter;
    this.occurredAt = requireOccurredAt(occurredAt);
    this.status = TransactionStatus.POSTED;
    this.reversalOf = reversalOf;
  }

  static Transaction post(
      Account account,
      TransactionType type,
      BigDecimal amount,
      BigDecimal balanceAfter,
      Instant occurredAt) {
    return new Transaction(account, type, amount, balanceAfter, occurredAt, null);
  }

  static Transaction reversing(
      Account account, Transaction original, BigDecimal balanceAfter, Instant occurredAt) {
    return new Transaction(
        account,
        TransactionType.REVERSAL,
        original.compensatingAmount(),
        balanceAfter,
        occurredAt,
        original);
  }

  public UUID transactionId() {
    return transactionId;
  }

  public String accountNumber() {
    return account.accountNumber();
  }

  public TransactionType type() {
    return type;
  }

  public BigDecimal amount() {
    return amount;
  }

  public BigDecimal balanceAfter() {
    return balanceAfter;
  }

  public Instant occurredAt() {
    return occurredAt;
  }

  public TransactionStatus status() {
    return status;
  }

  Long id() {
    return id;
  }

  Transaction reversalOf() {
    return reversalOf;
  }

  boolean belongsTo(Account candidate) {
    return candidate.equals(account);
  }

  void ensureReversible() {
    if (!type.isReversible()) {
      throw new TransactionNotReversibleException(transactionId);
    }
    if (status == TransactionStatus.REVERSED) {
      throw new TransactionAlreadyReversedException(transactionId);
    }
  }

  BigDecimal compensatingAmount() {
    return amount.negate();
  }

  void markReversed() {
    this.status = TransactionStatus.REVERSED;
  }

  private static Instant requireOccurredAt(Instant occurredAt) {
    if (occurredAt == null) {
      throw new IllegalArgumentException(MISSING_OCCURRED_AT_MESSAGE);
    }
    return occurredAt;
  }

  @Override
  public boolean equals(Object other) {
    if (this == other) {
      return true;
    }
    if (!(other instanceof Transaction transaction)) {
      return false;
    }
    Long currentId = id();
    return currentId != null && currentId.equals(transaction.id());
  }

  @Override
  public int hashCode() {
    return Transaction.class.hashCode();
  }
}
