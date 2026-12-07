package com.samuelcuti.corebanking.customer.infrastructure.adapter.in.web;

import com.samuelcuti.corebanking.customer.domain.model.Gender;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CustomerRequest(
    @NotBlank @Size(max = CustomerRequest.NAME_MAX_LENGTH) String name,
    @NotNull Gender gender,
    @NotNull Integer age,
    @NotNull @Pattern(regexp = CustomerRequest.IDENTIFICATION_PATTERN) String identification,
    @NotBlank @Size(max = CustomerRequest.ADDRESS_MAX_LENGTH) String address,
    @NotNull @Pattern(regexp = CustomerRequest.PHONE_PATTERN) String phone,
    @NotNull
        @Size(min = CustomerRequest.PASSWORD_MIN_LENGTH)
        @MaxUtf8Bytes(CustomerRequest.PASSWORD_MAX_BYTES)
        String password) {

  static final int NAME_MAX_LENGTH = 100;
  static final int ADDRESS_MAX_LENGTH = 200;
  static final String IDENTIFICATION_PATTERN = "^\\d{10}$";
  static final String PHONE_PATTERN = "^0\\d{8,9}$";
  static final int PASSWORD_MIN_LENGTH = 4;
  static final int PASSWORD_MAX_BYTES = 72;
  private static final String MASKED_PASSWORD = "****";

  @Override
  public String toString() {
    return ("CustomerRequest[name=%s, gender=%s, age=%s, identification=%s, "
            + "address=%s, phone=%s, password=%s]")
        .formatted(
            name,
            gender,
            age,
            identification,
            address,
            phone,
            password == null ? null : MASKED_PASSWORD);
  }
}
