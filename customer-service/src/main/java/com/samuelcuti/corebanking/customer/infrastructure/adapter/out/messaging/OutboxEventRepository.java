package com.samuelcuti.corebanking.customer.infrastructure.adapter.out.messaging;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface OutboxEventRepository extends JpaRepository<OutboxEvent, UUID> {

  @Query(
      value =
          """
          SELECT id, aggregate_id, event_type, aggregate_version, payload, trace_id,
                 occurred_at, published_at
          FROM outbox_event
          WHERE published_at IS NULL
          ORDER BY sequence_number
          LIMIT :batchSize
          FOR UPDATE SKIP LOCKED
          """,
      nativeQuery = true)
  List<OutboxEvent> lockNextUnpublishedBatch(@Param("batchSize") int batchSize);

  long countByPublishedAtIsNull();
}
