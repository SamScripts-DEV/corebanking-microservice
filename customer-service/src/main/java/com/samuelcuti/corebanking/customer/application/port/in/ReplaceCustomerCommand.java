package com.samuelcuti.corebanking.customer.application.port.in;

import com.samuelcuti.corebanking.customer.domain.model.Gender;
import java.util.UUID;

public record ReplaceCustomerCommand(
    UUID customerId,
    String name,
    Gender gender,
    int age,
    String identification,
    String address,
    String phone,
    String password) {

  private static final String MASKED_PASSWORD = "****";

  @Override
  public String toString() {
    return ("ReplaceCustomerCommand[customerId=%s, name=%s, gender=%s, age=%d, "
            + "identification=%s, address=%s, phone=%s, password=%s]")
        .formatted(customerId, name, gender, age, identification, address, phone, MASKED_PASSWORD);
  }
}
