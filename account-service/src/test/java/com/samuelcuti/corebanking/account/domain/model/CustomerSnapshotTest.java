package com.samuelcuti.corebanking.account.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import com.samuelcuti.corebanking.account.domain.exception.CustomerInactiveException;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class CustomerSnapshotTest {

  private static final UUID JOSE_LEMA_ID = UUID.fromString("9a3e5c1b-7d2f-4b8a-a6e4-2c1f0d9b7e35");
  private static final UUID MARIANELA_MONTALVO_ID =
      UUID.fromString("5c2d8e4f-1a3b-4c6d-9e8f-7a1b2c3d4e5f");
  private static final String JOSE_LEMA_NAME = "Jose Lema";
  private static final String JOSE_LUIS_LEMA_NAME = "Jose Luis Lema";
  private static final UUID CREATED_EVENT_ID =
      UUID.fromString("0b8e4c3a-9d2f-4a61-8e57-1c6f2a9d3b40");
  private static final UUID UPDATED_EVENT_ID =
      UUID.fromString("7d5a1f9c-3e8b-4c26-b0d4-9a2e6f1c8b53");
  private static final UUID DEACTIVATED_EVENT_ID =
      UUID.fromString("1d7e9f2a-4b6c-4d8e-a0f1-3b5c7d9e2f16");
  private static final UUID STALE_EVENT_ID =
      UUID.fromString("3f6a2b8c-5d1e-4f7a-b9c0-8e2d4a6b1c73");
  private static final UUID CONFLICTING_EVENT_ID =
      UUID.fromString("6e2b9d4f-8a1c-4f3e-b7d5-2c9a0e4f6b18");
  private static final long CREATED_VERSION = 1L;
  private static final long UPDATED_VERSION = 3L;
  private static final long DEACTIVATED_VERSION = 4L;
  private static final Instant CAPTURED_AT = Instant.parse("2026-12-07T15:30:01.000001Z");
  private static final Instant APPLIED_AT = Instant.parse("2026-12-07T16:05:13.000002Z");
  private static final String CUSTOMER_INACTIVE_CODE = "CUSTOMER_INACTIVE";

  @Test
  void captureCopiesTheRevisionState() {
    CustomerSnapshot snapshot = CustomerSnapshot.capture(joseLemaCreated(), CAPTURED_AT);

    assertThat(snapshot.customerId()).isEqualTo(JOSE_LEMA_ID);
    assertThat(snapshot.name()).isEqualTo(JOSE_LEMA_NAME);
    assertThat(snapshot.active()).isTrue();
    assertThat(snapshot.version()).isEqualTo(CREATED_VERSION);
    assertThat(snapshot.lastEventId()).isEqualTo(CREATED_EVENT_ID);
    assertThat(snapshot.updatedAt()).isEqualTo(CAPTURED_AT);
  }

  @Test
  void applyNewerRevisionReplacesTheState() {
    CustomerSnapshot snapshot = CustomerSnapshot.capture(joseLemaCreated(), CAPTURED_AT);

    boolean changed = snapshot.apply(joseLemaUpdated(), APPLIED_AT);

    assertThat(changed).isTrue();
    assertThat(snapshot.name()).isEqualTo(JOSE_LUIS_LEMA_NAME);
    assertThat(snapshot.active()).isTrue();
    assertThat(snapshot.version()).isEqualTo(UPDATED_VERSION);
    assertThat(snapshot.lastEventId()).isEqualTo(UPDATED_EVENT_ID);
    assertThat(snapshot.updatedAt()).isEqualTo(APPLIED_AT);
  }

  @ParameterizedTest
  @ValueSource(longs = {CREATED_VERSION, UPDATED_VERSION})
  void applyIgnoresDuplicateOrStaleRevision(long staleVersion) {
    CustomerSnapshot snapshot = CustomerSnapshot.capture(joseLemaUpdated(), CAPTURED_AT);
    CustomerRevision stale =
        new CustomerRevision(JOSE_LEMA_ID, staleVersion, JOSE_LEMA_NAME, false, STALE_EVENT_ID);

    boolean changed = snapshot.apply(stale, APPLIED_AT);

    assertThat(changed).isFalse();
    assertThat(snapshot.name()).isEqualTo(JOSE_LUIS_LEMA_NAME);
    assertThat(snapshot.active()).isTrue();
    assertThat(snapshot.version()).isEqualTo(UPDATED_VERSION);
    assertThat(snapshot.lastEventId()).isEqualTo(UPDATED_EVENT_ID);
    assertThat(snapshot.updatedAt()).isEqualTo(CAPTURED_AT);
  }

  @Test
  void applyDeactivatedRevisionLeavesTheSnapshotInactive() {
    CustomerSnapshot snapshot = CustomerSnapshot.capture(joseLemaUpdated(), CAPTURED_AT);
    CustomerRevision deactivated =
        new CustomerRevision(
            JOSE_LEMA_ID, DEACTIVATED_VERSION, JOSE_LUIS_LEMA_NAME, false, DEACTIVATED_EVENT_ID);

    boolean changed = snapshot.apply(deactivated, APPLIED_AT);

    assertThat(changed).isTrue();
    assertThat(snapshot.active()).isFalse();
    assertThat(snapshot.version()).isEqualTo(DEACTIVATED_VERSION);
    assertThat(snapshot.lastEventId()).isEqualTo(DEACTIVATED_EVENT_ID);
  }

  @Test
  void applyRejectsRevisionOfAnotherCustomer() {
    CustomerSnapshot snapshot = CustomerSnapshot.capture(joseLemaCreated(), CAPTURED_AT);
    CustomerRevision marianela =
        new CustomerRevision(
            MARIANELA_MONTALVO_ID, UPDATED_VERSION, "Marianela Montalvo", true, UPDATED_EVENT_ID);

    assertThatIllegalArgumentException()
        .isThrownBy(() -> snapshot.apply(marianela, APPLIED_AT))
        .withMessageContaining(MARIANELA_MONTALVO_ID.toString())
        .withMessageContaining(JOSE_LEMA_ID.toString());
    assertThat(snapshot.version()).isEqualTo(CREATED_VERSION);
  }

  @Test
  void conflictsWithSameVersionFromAnotherEvent() {
    CustomerSnapshot snapshot = CustomerSnapshot.capture(joseLemaUpdated(), CAPTURED_AT);
    CustomerRevision sameVersionFromAnotherEvent =
        new CustomerRevision(
            JOSE_LEMA_ID, UPDATED_VERSION, JOSE_LEMA_NAME, false, CONFLICTING_EVENT_ID);

    boolean conflicts = snapshot.conflictsWith(sameVersionFromAnotherEvent);

    assertThat(conflicts).isTrue();
  }

  @Test
  void doesNotConflictWithRedeliveredEvent() {
    CustomerSnapshot snapshot = CustomerSnapshot.capture(joseLemaUpdated(), CAPTURED_AT);

    boolean conflicts = snapshot.conflictsWith(joseLemaUpdated());

    assertThat(conflicts).isFalse();
  }

  @ParameterizedTest
  @ValueSource(longs = {CREATED_VERSION, DEACTIVATED_VERSION})
  void doesNotConflictWithAnotherVersion(long otherVersion) {
    CustomerSnapshot snapshot = CustomerSnapshot.capture(joseLemaUpdated(), CAPTURED_AT);
    CustomerRevision anotherVersion =
        new CustomerRevision(
            JOSE_LEMA_ID, otherVersion, JOSE_LEMA_NAME, true, CONFLICTING_EVENT_ID);

    boolean conflicts = snapshot.conflictsWith(anotherVersion);

    assertThat(conflicts).isFalse();
  }

  @Test
  void snapshotsOfTheSameCustomerAreEqual() {
    CustomerSnapshot created = CustomerSnapshot.capture(joseLemaCreated(), CAPTURED_AT);
    CustomerSnapshot updated = CustomerSnapshot.capture(joseLemaUpdated(), APPLIED_AT);

    assertThat(created).isEqualTo(updated).hasSameHashCodeAs(updated).isEqualTo(created);
  }

  @Test
  void snapshotsOfDifferentCustomersAreNotEqual() {
    CustomerSnapshot joseLema = CustomerSnapshot.capture(joseLemaCreated(), CAPTURED_AT);
    CustomerSnapshot marianela =
        CustomerSnapshot.capture(
            new CustomerRevision(
                MARIANELA_MONTALVO_ID,
                CREATED_VERSION,
                "Marianela Montalvo",
                true,
                CREATED_EVENT_ID),
            CAPTURED_AT);

    assertThat(joseLema).isNotEqualTo(marianela).isNotEqualTo(JOSE_LEMA_ID);
  }

  @Test
  void snapshotsWithoutIdentifierAreNotEqual() {
    CustomerSnapshot unidentified = new CustomerSnapshot();

    assertThat(unidentified).isNotEqualTo(new CustomerSnapshot());
  }

  @Test
  void ensureActiveAcceptsActiveCustomer() {
    CustomerSnapshot snapshot = CustomerSnapshot.capture(joseLemaCreated(), CAPTURED_AT);

    assertThatNoException().isThrownBy(snapshot::ensureActive);
  }

  @Test
  void ensureActiveFailsWithCustomerInactiveForDeactivatedCustomer() {
    CustomerSnapshot snapshot =
        CustomerSnapshot.capture(
            new CustomerRevision(
                JOSE_LEMA_ID, DEACTIVATED_VERSION, JOSE_LEMA_NAME, false, DEACTIVATED_EVENT_ID),
            APPLIED_AT);

    CustomerInactiveException exception =
        catchThrowableOfType(CustomerInactiveException.class, snapshot::ensureActive);

    assertThat(exception.errorCode()).isEqualTo(CUSTOMER_INACTIVE_CODE);
    assertThat(exception.messageArguments()).containsExactly(JOSE_LEMA_ID.toString());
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
