package com.samuelcuti.corebanking.account.domain.model;

import com.samuelcuti.corebanking.account.domain.exception.AccountHasBalanceException;
import com.samuelcuti.corebanking.account.domain.exception.AccountInactiveException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.UUID;
import java.util.regex.Pattern;

@Entity
@Table(name = "account")
public class Account {

  private static final int ACCOUNT_NUMBER_MIN_LENGTH = 6;
  private static final int ACCOUNT_NUMBER_MAX_LENGTH = 10;
  private static final Pattern ACCOUNT_NUMBER_FORMAT =
      Pattern.compile("\\d{" + ACCOUNT_NUMBER_MIN_LENGTH + "," + ACCOUNT_NUMBER_MAX_LENGTH + "}");
  private static final int TYPE_MAX_LENGTH = 8;
  private static final int MONEY_PRECISION = 15;
  private static final int MONEY_SCALE = 2;
  private static final int MONEY_INTEGER_DIGITS = MONEY_PRECISION - MONEY_SCALE;
  private static final String INVALID_ACCOUNT_NUMBER_MESSAGE =
      "Account number must have between %d and %d digits"
          .formatted(ACCOUNT_NUMBER_MIN_LENGTH, ACCOUNT_NUMBER_MAX_LENGTH);
  private static final String INVALID_INITIAL_BALANCE_MESSAGE =
      "Initial balance must be zero or positive, with at most %d decimals and %d integer digits"
          .formatted(MONEY_SCALE, MONEY_INTEGER_DIGITS);
  private static final String MISSING_TYPE_MESSAGE = "Account type is required";
  private static final String MISSING_CUSTOMER_ID_MESSAGE = "Customer id is required";

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(
      name = "account_number",
      nullable = false,
      updatable = false,
      length = ACCOUNT_NUMBER_MAX_LENGTH)
  private String accountNumber;

  @Enumerated(EnumType.STRING)
  @Column(name = "type", nullable = false, length = TYPE_MAX_LENGTH)
  private AccountType type;

  @Column(
      name = "initial_balance",
      nullable = false,
      precision = MONEY_PRECISION,
      scale = MONEY_SCALE)
  private BigDecimal initialBalance;

  @Column(
      name = "available_balance",
      nullable = false,
      precision = MONEY_PRECISION,
      scale = MONEY_SCALE)
  private BigDecimal availableBalance;

  @Column(name = "customer_id", nullable = false, updatable = false)
  private UUID customerId;

  @Column(name = "active", nullable = false)
  private boolean active;

  protected Account() {}

  private Account(
      String accountNumber, AccountType type, BigDecimal initialBalance, UUID customerId) {
    this.accountNumber = requireValidAccountNumber(accountNumber);
    this.type = requirePresent(type, MISSING_TYPE_MESSAGE);
    this.initialBalance = toInitialBalance(initialBalance);
    this.availableBalance = this.initialBalance;
    this.customerId = requirePresent(customerId, MISSING_CUSTOMER_ID_MESSAGE);
    this.active = true;
  }

  public static Account open(
      String accountNumber, AccountType type, BigDecimal initialBalance, UUID customerId) {
    return new Account(accountNumber, type, initialBalance, customerId);
  }

  public void changeType(AccountType newType) {
    ensureActive();
    this.type = requirePresent(newType, MISSING_TYPE_MESSAGE);
  }

  public void changeInitialBalance(BigDecimal newInitialBalance) {
    ensureActive();
    BigDecimal normalized = toInitialBalance(newInitialBalance);
    if (normalized.compareTo(initialBalance) != 0) {
      this.initialBalance = normalized;
      this.availableBalance = normalized;
    }
  }

  public void deactivate() {
    ensureActive();
    if (hasBalance()) {
      throw new AccountHasBalanceException(accountNumber);
    }
    this.active = false;
  }

  public String accountNumber() {
    return accountNumber;
  }

  public AccountType type() {
    return type;
  }

  public BigDecimal initialBalance() {
    return initialBalance;
  }

  public BigDecimal availableBalance() {
    return availableBalance;
  }

  public UUID customerId() {
    return customerId;
  }

  public boolean active() {
    return active;
  }

  Long id() {
    return id;
  }

  private void ensureActive() {
    if (!active) {
      throw new AccountInactiveException(accountNumber);
    }
  }

  private boolean hasBalance() {
    return availableBalance.compareTo(BigDecimal.ZERO) != 0;
  }

  private static String requireValidAccountNumber(String candidate) {
    if (candidate == null || !ACCOUNT_NUMBER_FORMAT.matcher(candidate).matches()) {
      throw new IllegalArgumentException(INVALID_ACCOUNT_NUMBER_MESSAGE);
    }
    return candidate;
  }

  private static <T> T requirePresent(T value, String message) {
    if (value == null) {
      throw new IllegalArgumentException(message);
    }
    return value;
  }

  private static BigDecimal toInitialBalance(BigDecimal amount) {
    if (!isStorableNonNegativeMoney(amount)) {
      throw new IllegalArgumentException(INVALID_INITIAL_BALANCE_MESSAGE);
    }
    return amount.setScale(MONEY_SCALE, RoundingMode.UNNECESSARY);
  }

  private static boolean isStorableNonNegativeMoney(BigDecimal amount) {
    return amount != null
        && amount.compareTo(BigDecimal.ZERO) >= 0
        && amount.stripTrailingZeros().scale() <= MONEY_SCALE
        && amount.precision() - amount.scale() <= MONEY_INTEGER_DIGITS;
  }

  @Override
  public boolean equals(Object other) {
    if (this == other) {
      return true;
    }
    if (!(other instanceof Account account)) {
      return false;
    }
    Long currentId = id();
    return currentId != null && currentId.equals(account.id());
  }

  @Override
  public int hashCode() {
    return Account.class.hashCode();
  }
}
