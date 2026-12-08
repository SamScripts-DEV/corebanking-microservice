package com.samuelcuti.corebanking.customer.application.port.in;

import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.JOSE_LEMA_ADDRESS;
import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.JOSE_LEMA_AGE;
import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.JOSE_LEMA_GENDER;
import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.JOSE_LEMA_IDENTIFICATION;
import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.JOSE_LEMA_NAME;
import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.JOSE_LEMA_PHONE;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class CustomerCommandsTest {

  private static final String JOSE_LEMA_PASSWORD = "1234";
  private static final UUID JOSE_LEMA_CUSTOMER_ID =
      UUID.fromString("8d3f6b2a-5c7e-4f19-a0b4-6e2d9c7f1a35");
  private static final String MASKED_PASSWORD = "password=****";
  private static final String ABSENT_PASSWORD = "password=null";
  private static final String VISIBLE_NAME = "name=" + JOSE_LEMA_NAME;

  @ParameterizedTest
  @MethodSource("commandsCarryingJoseLemaPassword")
  void toStringMasksPasswordAndKeepsProfileVisible(Object command) {
    String rendered = command.toString();

    assertThat(rendered).contains(MASKED_PASSWORD, VISIBLE_NAME).doesNotContain(JOSE_LEMA_PASSWORD);
  }

  @Test
  void updateCommandWithoutPasswordShowsItAsNull() {
    UpdateCustomerCommand onlyAddress =
        new UpdateCustomerCommand(
            JOSE_LEMA_CUSTOMER_ID, null, null, null, null, JOSE_LEMA_ADDRESS, null, null);

    String rendered = onlyAddress.toString();

    assertThat(rendered).contains(ABSENT_PASSWORD).doesNotContain(MASKED_PASSWORD);
  }

  private static Stream<Object> commandsCarryingJoseLemaPassword() {
    return Stream.of(
        new RegisterCustomerCommand(
            JOSE_LEMA_NAME,
            JOSE_LEMA_GENDER,
            JOSE_LEMA_AGE,
            JOSE_LEMA_IDENTIFICATION,
            JOSE_LEMA_ADDRESS,
            JOSE_LEMA_PHONE,
            JOSE_LEMA_PASSWORD),
        new ReplaceCustomerCommand(
            JOSE_LEMA_CUSTOMER_ID,
            JOSE_LEMA_NAME,
            JOSE_LEMA_GENDER,
            JOSE_LEMA_AGE,
            JOSE_LEMA_IDENTIFICATION,
            JOSE_LEMA_ADDRESS,
            JOSE_LEMA_PHONE,
            JOSE_LEMA_PASSWORD),
        new UpdateCustomerCommand(
            JOSE_LEMA_CUSTOMER_ID,
            JOSE_LEMA_NAME,
            null,
            null,
            null,
            null,
            null,
            JOSE_LEMA_PASSWORD));
  }
}
