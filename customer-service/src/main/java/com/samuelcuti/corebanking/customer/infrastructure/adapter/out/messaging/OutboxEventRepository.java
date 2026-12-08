package com.samuelcuti.corebanking.customer.infrastructure.adapter.out.messaging;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface OutboxEventRepository extends JpaRepository<OutboxEvent, UUID> {}
