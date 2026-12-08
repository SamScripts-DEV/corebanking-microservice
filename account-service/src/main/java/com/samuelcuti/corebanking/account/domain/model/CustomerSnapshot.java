package com.samuelcuti.corebanking.account.domain.model;

import com.samuelcuti.corebanking.account.domain.exception.CustomerInactiveException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "customer_snapshot")
public class CustomerSnapshot {

  private static final int NAME_MAX_LENGTH = 100;
  private static final String FOREIGN_REVISION_MESSAGE =
      "Revision of customer %s cannot be applied to the snapshot of customer %s";

  @Id
  @Column(name = "customer_id", nullable = false, updatable = false)
  private UUID customerId;

  @Column(name = "name", nullable = false, length = NAME_MAX_LENGTH)
  private String name;

  @Column(name = "active", nullable = false)
  private boolean active;

  @Column(name = "version", nullable = false)
  private long version;

  @Column(name = "last_event_id", nullable = false)
  private UUID lastEventId;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  protected CustomerSnapshot() {}

  private CustomerSnapshot(CustomerRevision revision, Instant capturedAt) {
    this.customerId = revision.customerId();
    copyStateOf(revision, capturedAt);
  }

  public static CustomerSnapshot capture(CustomerRevision revision, Instant capturedAt) {
    return new CustomerSnapshot(revision, capturedAt);
  }

  public boolean apply(CustomerRevision revision, Instant appliedAt) {
    ensureSameCustomer(revision);
    if (!supersedes(revision)) {
      return false;
    }
    copyStateOf(revision, appliedAt);
    return true;
  }

  public boolean conflictsWith(CustomerRevision revision) {
    return revision.version() == version && !revision.eventId().equals(lastEventId);
  }

  public void ensureActive() {
    if (!active) {
      throw new CustomerInactiveException(customerId);
    }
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

  public String name() {
    return name;
  }

  UUID lastEventId() {
    return lastEventId;
  }

  Instant updatedAt() {
    return updatedAt;
  }

  private boolean supersedes(CustomerRevision revision) {
    return revision.version() > version;
  }

  private void ensureSameCustomer(CustomerRevision revision) {
    if (!customerId.equals(revision.customerId())) {
      throw new IllegalArgumentException(
          FOREIGN_REVISION_MESSAGE.formatted(revision.customerId(), customerId));
    }
  }

  private void copyStateOf(CustomerRevision revision, Instant changedAt) {
    this.name = revision.name();
    this.active = revision.active();
    this.version = revision.version();
    this.lastEventId = revision.eventId();
    this.updatedAt = changedAt;
  }

  @Override
  public boolean equals(Object other) {
    if (this == other) {
      return true;
    }
    if (!(other instanceof CustomerSnapshot snapshot)) {
      return false;
    }
    UUID currentId = customerId();
    return currentId != null && currentId.equals(snapshot.customerId());
  }

  @Override
  public int hashCode() {
    return CustomerSnapshot.class.hashCode();
  }
}
