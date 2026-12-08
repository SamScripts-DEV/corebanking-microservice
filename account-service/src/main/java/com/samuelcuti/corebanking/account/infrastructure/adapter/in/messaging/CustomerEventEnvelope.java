package com.samuelcuti.corebanking.account.infrastructure.adapter.in.messaging;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.samuelcuti.corebanking.account.domain.model.CustomerRevision;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.UUID;

@JsonIgnoreProperties(ignoreUnknown = true)
record CustomerEventEnvelope(
    @NotNull UUID eventId,
    @NotNull @Pattern(regexp = CustomerEventEnvelope.KNOWN_TYPES) String type,
    @NotNull UUID aggregateId,
    @NotNull @Positive Long version,
    @NotNull @Valid Payload payload) {

  static final String KNOWN_TYPES = "CustomerCreated|CustomerUpdated|CustomerDeactivated";
  static final int NAME_MAX_LENGTH = 100;

  @AssertTrue
  public boolean isPayloadOfAggregate() {
    return payload == null || aggregateId == null || aggregateId.equals(payload.customerId());
  }

  CustomerRevision toRevision() {
    return new CustomerRevision(aggregateId, version, payload.name(), payload.active(), eventId);
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  record Payload(
      @NotNull UUID customerId,
      @NotBlank @Size(max = CustomerEventEnvelope.NAME_MAX_LENGTH) String name,
      @NotNull Boolean active) {}
}
