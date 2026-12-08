package com.samuelcuti.corebanking.account.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.samuelcuti.corebanking.account.application.port.out.CustomerSnapshotRepository;
import com.samuelcuti.corebanking.account.domain.model.CustomerRevision;
import com.samuelcuti.corebanking.account.domain.model.CustomerSnapshot;
import jakarta.persistence.EntityExistsException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

@ExtendWith({MockitoExtension.class, OutputCaptureExtension.class})
class CustomerSnapshotServiceTest {

  private static final UUID JOSE_LEMA_ID = UUID.fromString("9a3e5c1b-7d2f-4b8a-a6e4-2c1f0d9b7e35");
  private static final String JOSE_LEMA_NAME = "Jose Lema";
  private static final String JOSE_LUIS_LEMA_NAME = "Jose Luis Lema";
  private static final UUID CREATED_EVENT_ID =
      UUID.fromString("0b8e4c3a-9d2f-4a61-8e57-1c6f2a9d3b40");
  private static final UUID UPDATED_EVENT_ID =
      UUID.fromString("7d5a1f9c-3e8b-4c26-b0d4-9a2e6f1c8b53");
  private static final UUID CONFLICTING_EVENT_ID =
      UUID.fromString("6e2b9d4f-8a1c-4f3e-b7d5-2c9a0e4f6b18");
  private static final long CREATED_VERSION = 1L;
  private static final long UPDATED_VERSION = 2L;
  private static final Instant CAPTURED_AT = Instant.parse("2026-12-07T15:30:01.000001Z");
  private static final Instant SYNCHRONIZED_AT = Instant.parse("2026-12-07T16:05:13.123456789Z");
  private static final Instant SYNCHRONIZED_AT_IN_MICROS =
      Instant.parse("2026-12-07T16:05:13.123456Z");
  private static final String WARN_LEVEL = "WARN";
  private static final String CONFLICT_WARNING = "already holds version";
  private static final String SNAPSHOT_ALREADY_ADDED = "customer snapshot already added";

  @Mock private CustomerSnapshotRepository customerSnapshotRepository;
  @Captor private ArgumentCaptor<CustomerSnapshot> addedSnapshot;

  private CustomerSnapshotService customerSnapshotService;

  @BeforeEach
  void createService() {
    customerSnapshotService =
        new CustomerSnapshotService(
            customerSnapshotRepository, Clock.fixed(SYNCHRONIZED_AT, ZoneOffset.UTC));
  }

  @Test
  void synchronizeCapturesUnknownCustomerWithTimeTruncatedToMicros() {
    when(customerSnapshotRepository.findLockedById(JOSE_LEMA_ID)).thenReturn(Optional.empty());

    customerSnapshotService.synchronize(joseLemaCreated());

    verify(customerSnapshotRepository).add(addedSnapshot.capture());
    assertThat(addedSnapshot.getValue())
        .usingRecursiveComparison()
        .isEqualTo(CustomerSnapshot.capture(joseLemaCreated(), SYNCHRONIZED_AT_IN_MICROS));
  }

  @Test
  void synchronizeAppliesNewerRevisionToStoredSnapshotWithoutAddingIt() {
    CustomerSnapshot stored = CustomerSnapshot.capture(joseLemaCreated(), CAPTURED_AT);
    when(customerSnapshotRepository.findLockedById(JOSE_LEMA_ID)).thenReturn(Optional.of(stored));

    customerSnapshotService.synchronize(joseLemaUpdated());

    assertThat(stored)
        .usingRecursiveComparison()
        .isEqualTo(CustomerSnapshot.capture(joseLemaUpdated(), SYNCHRONIZED_AT_IN_MICROS));
    verify(customerSnapshotRepository, never()).add(any());
  }

  @Test
  void synchronizeIgnoresRedeliveredEventWithoutWarning(CapturedOutput output) {
    CustomerSnapshot stored = CustomerSnapshot.capture(joseLemaUpdated(), CAPTURED_AT);
    when(customerSnapshotRepository.findLockedById(JOSE_LEMA_ID)).thenReturn(Optional.of(stored));

    customerSnapshotService.synchronize(joseLemaUpdated());

    assertThat(stored)
        .usingRecursiveComparison()
        .isEqualTo(CustomerSnapshot.capture(joseLemaUpdated(), CAPTURED_AT));
    verify(customerSnapshotRepository, never()).add(any());
    assertThat(output).doesNotContain(CONFLICT_WARNING);
  }

  @Test
  void synchronizeIgnoresStaleRevisionWithoutWarning(CapturedOutput output) {
    CustomerSnapshot stored = CustomerSnapshot.capture(joseLemaUpdated(), CAPTURED_AT);
    when(customerSnapshotRepository.findLockedById(JOSE_LEMA_ID)).thenReturn(Optional.of(stored));

    customerSnapshotService.synchronize(joseLemaCreated());

    assertThat(stored)
        .usingRecursiveComparison()
        .isEqualTo(CustomerSnapshot.capture(joseLemaUpdated(), CAPTURED_AT));
    verify(customerSnapshotRepository, never()).add(any());
    assertThat(output).doesNotContain(CONFLICT_WARNING);
  }

  @Test
  void synchronizeWarnsAndKeepsStateWhenSameVersionComesFromAnotherEvent(CapturedOutput output) {
    CustomerSnapshot stored = CustomerSnapshot.capture(joseLemaUpdated(), CAPTURED_AT);
    when(customerSnapshotRepository.findLockedById(JOSE_LEMA_ID)).thenReturn(Optional.of(stored));
    CustomerRevision conflicting =
        new CustomerRevision(
            JOSE_LEMA_ID, UPDATED_VERSION, JOSE_LEMA_NAME, false, CONFLICTING_EVENT_ID);

    customerSnapshotService.synchronize(conflicting);

    assertThat(stored)
        .usingRecursiveComparison()
        .isEqualTo(CustomerSnapshot.capture(joseLemaUpdated(), CAPTURED_AT));
    assertThat(output).contains(WARN_LEVEL, CONFLICT_WARNING, CONFLICTING_EVENT_ID.toString());
  }

  @Test
  void synchronizePropagatesFailureToAddSnapshot() {
    when(customerSnapshotRepository.findLockedById(JOSE_LEMA_ID)).thenReturn(Optional.empty());
    EntityExistsException snapshotAlreadyAdded = new EntityExistsException(SNAPSHOT_ALREADY_ADDED);
    doThrow(snapshotAlreadyAdded).when(customerSnapshotRepository).add(any());

    Throwable thrown = catchThrowable(() -> customerSnapshotService.synchronize(joseLemaCreated()));

    assertThat(thrown).isSameAs(snapshotAlreadyAdded);
  }

  private static CustomerRevision joseLemaCreated() {
    return new CustomerRevision(
        JOSE_LEMA_ID, CREATED_VERSION, JOSE_LEMA_NAME, true, CREATED_EVENT_ID);
  }

  private static CustomerRevision joseLemaUpdated() {
    return new CustomerRevision(
        JOSE_LEMA_ID, UPDATED_VERSION, JOSE_LUIS_LEMA_NAME, true, UPDATED_EVENT_ID);
  }
}
