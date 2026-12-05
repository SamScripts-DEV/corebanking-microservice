package com.samuelcuti.corebanking.customer.domain.model;

import com.samuelcuti.corebanking.customer.domain.exception.CustomerInactiveException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.PrimaryKeyJoinColumn;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "customer")
@PrimaryKeyJoinColumn(name = "id")
public class Customer extends Person {

  private static final long INITIAL_VERSION = 1L;
  private static final int PASSWORD_HASH_LENGTH = 60;

  @Column(name = "customer_id", nullable = false, updatable = false)
  private UUID customerId;

  @Column(name = "password_hash", nullable = false, length = PASSWORD_HASH_LENGTH)
  private String passwordHash;

  @Column(name = "active", nullable = false)
  private boolean active;

  @Column(name = "version", nullable = false)
  private long version;

  protected Customer() {}

  private Customer(
      String name,
      Gender gender,
      int age,
      Identification identification,
      String address,
      String phone,
      String passwordHash) {
    super(name, gender, age, identification, address, phone);
    this.customerId = UUID.randomUUID();
    this.passwordHash = passwordHash;
    this.active = true;
    this.version = INITIAL_VERSION;
  }

  public static Customer register(
      String name,
      Gender gender,
      int age,
      Identification identification,
      String address,
      String phone,
      String passwordHash) {
    return new Customer(name, gender, age, identification, address, phone, passwordHash);
  }

  public void updateProfile(
      String name,
      Gender gender,
      int age,
      Identification identification,
      String address,
      String phone) {
    ensureActive();
    changePersonalData(name, gender, age, identification, address, phone);
    incrementVersion();
  }

  public void changePassword(String newPasswordHash) {
    ensureActive();
    this.passwordHash = newPasswordHash;
    incrementVersion();
  }

  public void deactivate() {
    ensureActive();
    this.active = false;
    incrementVersion();
  }

  public UUID customerId() {
    return customerId;
  }

  public boolean active() {
    return active;
  }

  public long version() {
    return version;
  }

  String passwordHash() {
    return passwordHash;
  }

  private void ensureActive() {
    if (!active) {
      throw new CustomerInactiveException(customerId);
    }
  }

  private void incrementVersion() {
    version++;
  }

  @Override
  public boolean equals(Object other) {
    if (this == other) {
      return true;
    }
    if (!(other instanceof Customer customer)) {
      return false;
    }
    Long currentId = id();
    return currentId != null && currentId.equals(customer.id());
  }

  @Override
  public int hashCode() {
    return Customer.class.hashCode();
  }
}
