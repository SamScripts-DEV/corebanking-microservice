package com.samuelcuti.corebanking.account.infrastructure.adapter.out.persistence;

import com.samuelcuti.corebanking.account.domain.model.CustomerSnapshot;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

interface CustomerSnapshotJpaRepository extends JpaRepository<CustomerSnapshot, UUID> {

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  Optional<CustomerSnapshot> findLockedByCustomerId(UUID customerId);
}
