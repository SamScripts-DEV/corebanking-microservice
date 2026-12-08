package com.samuelcuti.corebanking.account.infrastructure.adapter.out.persistence;

import com.samuelcuti.corebanking.account.application.port.out.CustomerSnapshotRepository;
import com.samuelcuti.corebanking.account.domain.model.CustomerSnapshot;
import jakarta.persistence.EntityManager;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
final class CustomerSnapshotPersistenceAdapter implements CustomerSnapshotRepository {

  private final CustomerSnapshotJpaRepository customerSnapshotJpaRepository;
  private final EntityManager entityManager;

  CustomerSnapshotPersistenceAdapter(
      CustomerSnapshotJpaRepository customerSnapshotJpaRepository, EntityManager entityManager) {
    this.customerSnapshotJpaRepository = customerSnapshotJpaRepository;
    this.entityManager = entityManager;
  }

  @Override
  public Optional<CustomerSnapshot> findById(UUID customerId) {
    return customerSnapshotJpaRepository.findById(customerId);
  }

  @Override
  public Optional<CustomerSnapshot> findLockedById(UUID customerId) {
    return customerSnapshotJpaRepository.findLockedByCustomerId(customerId);
  }

  @Override
  public void add(CustomerSnapshot snapshot) {
    entityManager.persist(snapshot);
  }
}
