package com.samuelcuti.corebanking.customer.infrastructure.adapter.out.messaging;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Persistable;

@Entity
@Table(name = "outbox_event")
class OutboxEvent implements Persistable<UUID> {

  private static final int EVENT_TYPE_MAX_LENGTH = 30;
  private static final int TRACE_ID_LENGTH = 32;

  @Id
  @Column(name = "id", nullable = false, updatable = false)
  private UUID id;

  @Column(name = "aggregate_id", nullable = false, updatable = false)
  private UUID aggregateId;

  @Column(name = "event_type", nullable = false, updatable = false, length = EVENT_TYPE_MAX_LENGTH)
  private String eventType;

  @Column(name = "aggregate_version", nullable = false, updatable = false)
  private long aggregateVersion;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "payload", nullable = false, updatable = false)
  private String payload;

  @Column(name = "trace_id", updatable = false, length = TRACE_ID_LENGTH)
  private @Nullable String traceId;

  @Column(name = "occurred_at", nullable = false, updatable = false)
  private Instant occurredAt;

  @Column(name = "published_at")
  private @Nullable Instant publishedAt;

  @Transient private boolean newlyRecorded = true;

  protected OutboxEvent() {}

  private OutboxEvent(CustomerEventEnvelope envelope, String serializedEnvelope) {
    this.id = envelope.eventId();
    this.aggregateId = envelope.aggregateId();
    this.eventType = envelope.type();
    this.aggregateVersion = envelope.version();
    this.payload = serializedEnvelope;
    this.traceId = envelope.traceId();
    this.occurredAt = envelope.occurredAt();
  }

  static OutboxEvent pending(CustomerEventEnvelope envelope, String serializedEnvelope) {
    return new OutboxEvent(envelope, serializedEnvelope);
  }

  void markPublished(Instant publishedAt) {
    this.publishedAt = publishedAt;
  }

  UUID aggregateId() {
    return aggregateId;
  }

  String payload() {
    return payload;
  }

  @Nullable String traceId() {
    return traceId;
  }

  @Override
  public UUID getId() {
    return id;
  }

  @Override
  public boolean isNew() {
    return newlyRecorded;
  }

  @PostLoad
  @PostPersist
  void markPersisted() {
    newlyRecorded = false;
  }

  @Override
  public boolean equals(Object other) {
    if (this == other) {
      return true;
    }
    if (!(other instanceof OutboxEvent outboxEvent)) {
      return false;
    }
    return id != null && id.equals(outboxEvent.getId());
  }

  @Override
  public int hashCode() {
    return OutboxEvent.class.hashCode();
  }
}
