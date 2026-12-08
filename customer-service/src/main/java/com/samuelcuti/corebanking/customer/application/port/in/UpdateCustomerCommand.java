package com.samuelcuti.corebanking.customer.application.port.in;

import com.samuelcuti.corebanking.customer.domain.model.Gender;
import java.util.UUID;

public record UpdateCustomerCommand(
    UUID customerId,
    String name,
    Gender gender,
    Integer age,
    String identification,
    String address,
    String phone,
    String password) {

  private static final String MASKED_PASSWORD = "****";

  @Override
  public String toString() {
    return ("UpdateCustomerCommand[customerId=%s, name=%s, gender=%s, age=%s, "
            + "identification=%s, address=%s, phone=%s, password=%s]")
        .formatted(
            customerId,
            name,
            gender,
            age,
            identification,
            address,
            phone,
            password == null ? null : MASKED_PASSWORD);
  }
}
