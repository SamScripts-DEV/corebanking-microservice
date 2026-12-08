package com.samuelcuti.corebanking.account.domain.model;

import java.util.UUID;

public record CustomerRevision(
    UUID customerId, long version, String name, boolean active, UUID eventId) {}
