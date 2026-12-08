package com.samuelcuti.corebanking.account.application.port.out;

import com.samuelcuti.corebanking.account.domain.model.CustomerSnapshot;
import java.util.Optional;
import java.util.UUID;

public interface CustomerSnapshotRepository {

  Optional<CustomerSnapshot> findById(UUID customerId);

  Optional<CustomerSnapshot> findLockedById(UUID customerId);

  void add(CustomerSnapshot snapshot);
}
