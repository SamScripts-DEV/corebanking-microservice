package com.samuelcuti.corebanking.customer.infrastructure.adapter.in.web;

import com.samuelcuti.corebanking.customer.domain.model.Gender;
import java.util.UUID;

public record CustomerResponse(
    UUID customerId,
    String name,
    Gender gender,
    int age,
    String identification,
    String address,
    String phone,
    boolean active) {}
