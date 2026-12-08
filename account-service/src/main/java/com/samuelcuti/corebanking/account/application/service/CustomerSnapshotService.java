package com.samuelcuti.corebanking.account.application.service;

import com.samuelcuti.corebanking.account.application.port.in.SynchronizeCustomerUseCase;
import com.samuelcuti.corebanking.account.application.port.out.CustomerSnapshotRepository;
import com.samuelcuti.corebanking.account.domain.model.CustomerRevision;
import com.samuelcuti.corebanking.account.domain.model.CustomerSnapshot;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.ProxyType;
import org.springframework.context.annotation.Proxyable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Proxyable(ProxyType.INTERFACES)
@Transactional
final class CustomerSnapshotService implements SynchronizeCustomerUseCase {

  private static final Logger LOG = LoggerFactory.getLogger(CustomerSnapshotService.class);

  private final CustomerSnapshotRepository customerSnapshotRepository;
  private final Clock clock;

  CustomerSnapshotService(CustomerSnapshotRepository customerSnapshotRepository, Clock clock) {
    this.customerSnapshotRepository = customerSnapshotRepository;
    this.clock = clock;
  }

  @Override
  public void synchronize(CustomerRevision revision) {
    Instant synchronizedAt = Instant.now(clock).truncatedTo(ChronoUnit.MICROS);
    customerSnapshotRepository
        .findLockedById(revision.customerId())
        .ifPresentOrElse(
            snapshot -> applyRevision(snapshot, revision, synchronizedAt),
            () -> captureSnapshot(revision, synchronizedAt));
  }

  private void captureSnapshot(CustomerRevision revision, Instant capturedAt) {
    customerSnapshotRepository.add(CustomerSnapshot.capture(revision, capturedAt));
    LOG.info(
        "Customer snapshot {} captured at version {}", revision.customerId(), revision.version());
  }

  private void applyRevision(
      CustomerSnapshot snapshot, CustomerRevision revision, Instant appliedAt) {
    long previousVersion = snapshot.version();
    if (snapshot.apply(revision, appliedAt)) {
      LOG.info(
          "Customer snapshot {} moved from version {} to {}",
          revision.customerId(),
          previousVersion,
          revision.version());
      return;
    }
    if (snapshot.conflictsWith(revision)) {
      LOG.warn(
          "Customer snapshot {} already holds version {} from another event; event {} ignored",
          revision.customerId(),
          revision.version(),
          revision.eventId());
      return;
    }
    LOG.debug(
        "Customer revision {} of customer {} ignored: snapshot is at version {}",
        revision.version(),
        revision.customerId(),
        snapshot.version());
  }
}
