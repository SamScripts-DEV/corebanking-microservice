package com.samuelcuti.corebanking.customer.infrastructure.adapter.in.web;

import com.samuelcuti.corebanking.customer.domain.model.Gender;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CustomerPatchRequest(
    @Pattern(
            regexp = CustomerPatchRequest.CONTAINS_NON_WHITESPACE,
            message = CustomerPatchRequest.NOT_BLANK_MESSAGE)
        @Size(max = CustomerRequest.NAME_MAX_LENGTH)
        String name,
    Gender gender,
    Integer age,
    @Pattern(regexp = CustomerRequest.IDENTIFICATION_PATTERN) String identification,
    @Pattern(
            regexp = CustomerPatchRequest.CONTAINS_NON_WHITESPACE,
            message = CustomerPatchRequest.NOT_BLANK_MESSAGE)
        @Size(max = CustomerRequest.ADDRESS_MAX_LENGTH)
        String address,
    @Pattern(regexp = CustomerRequest.PHONE_PATTERN) String phone,
    @Size(min = CustomerRequest.PASSWORD_MIN_LENGTH)
        @MaxUtf8Bytes(CustomerRequest.PASSWORD_MAX_BYTES)
        String password) {

  private static final String CONTAINS_NON_WHITESPACE = "(?s).*\\S.*";
  private static final String NOT_BLANK_MESSAGE =
      "{jakarta.validation.constraints.NotBlank.message}";
  private static final String MASKED_PASSWORD = "****";

  @Override
  public String toString() {
    return ("CustomerPatchRequest[name=%s, gender=%s, age=%s, identification=%s, "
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
