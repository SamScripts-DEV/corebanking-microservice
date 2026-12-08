package com.samuelcuti.corebanking.customer.infrastructure.adapter.in.web;

import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.JOSE_LEMA_ADDRESS;
import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.JOSE_LEMA_AGE;
import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.JOSE_LEMA_GENDER;
import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.JOSE_LEMA_IDENTIFICATION;
import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.JOSE_LEMA_NAME;
import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.JOSE_LEMA_PHONE;

import com.samuelcuti.corebanking.customer.domain.model.Gender;

final class CustomerRequestTestBuilder {

  static final String JOSE_LEMA_PASSWORD = "1234";

  private String name;
  private Gender gender;
  private Integer age;
  private String identification;
  private String address;
  private String phone;
  private String password;

  private CustomerRequestTestBuilder() {}

  static CustomerRequestTestBuilder aJoseLemaRequest() {
    CustomerRequestTestBuilder builder = new CustomerRequestTestBuilder();
    builder.name = JOSE_LEMA_NAME;
    builder.gender = JOSE_LEMA_GENDER;
    builder.age = JOSE_LEMA_AGE;
    builder.identification = JOSE_LEMA_IDENTIFICATION;
    builder.address = JOSE_LEMA_ADDRESS;
    builder.phone = JOSE_LEMA_PHONE;
    builder.password = JOSE_LEMA_PASSWORD;
    return builder;
  }

  static CustomerRequestTestBuilder anEmptyRequest() {
    return new CustomerRequestTestBuilder();
  }

  CustomerRequestTestBuilder withName(String name) {
    this.name = name;
    return this;
  }

  CustomerRequestTestBuilder withAge(Integer age) {
    this.age = age;
    return this;
  }

  CustomerRequestTestBuilder withIdentification(String identification) {
    this.identification = identification;
    return this;
  }

  CustomerRequestTestBuilder withAddress(String address) {
    this.address = address;
    return this;
  }

  CustomerRequestTestBuilder withPhone(String phone) {
    this.phone = phone;
    return this;
  }

  CustomerRequestTestBuilder withPassword(String password) {
    this.password = password;
    return this;
  }

  CustomerRequest build() {
    return new CustomerRequest(name, gender, age, identification, address, phone, password);
  }

  CustomerPatchRequest buildPatch() {
    return new CustomerPatchRequest(name, gender, age, identification, address, phone, password);
  }
}
