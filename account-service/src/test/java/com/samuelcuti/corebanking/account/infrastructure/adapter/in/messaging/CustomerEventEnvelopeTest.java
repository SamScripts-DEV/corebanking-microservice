package com.samuelcuti.corebanking.account.infrastructure.adapter.in.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.junit.jupiter.api.Named.named;
import static org.junit.jupiter.params.provider.Arguments.arguments;

import com.samuelcuti.corebanking.account.domain.model.CustomerRevision;
import com.samuelcuti.corebanking.account.infrastructure.adapter.in.messaging.CustomerEventEnvelope.Payload;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.lang.annotation.Annotation;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class CustomerEventEnvelopeTest {

  private static final UUID JOSE_LEMA_ID = UUID.fromString("9a3e5c1b-7d2f-4b8a-a6e4-2c1f0d9b7e35");
  private static final UUID MARIANELA_MONTALVO_ID =
      UUID.fromString("3f6c2a8e-5b1d-4e9f-9c7a-8d2b4e6f1a05");
  private static final UUID CREATED_EVENT_ID =
      UUID.fromString("0b8e4c3a-9d2f-4a61-8e57-1c6f2a9d3b40");
  private static final UUID DEACTIVATED_EVENT_ID =
      UUID.fromString("1d7e9f2a-4b6c-4d8e-a0f1-3b5c7d9e2f16");
  private static final String CUSTOMER_CREATED = "CustomerCreated";
  private static final String CUSTOMER_DEACTIVATED = "CustomerDeactivated";
  private static final String UNKNOWN_TYPE = "CustomerMerged";
  private static final String JOSE_LEMA_NAME = "Jose Lema";
  private static final String JOSE_LUIS_LEMA_NAME = "Jose Luis Lema";
  private static final String MARIANELA_MONTALVO_NAME = "Marianela Montalvo";
  private static final String BLANK_NAME = "   ";
  private static final String NAME_CHARACTER = "a";
  private static final long CREATED_VERSION = 1L;
  private static final long DEACTIVATED_VERSION = 4L;
  private static final long ZERO_VERSION = 0L;
  private static final Payload JOSE_LEMA_PAYLOAD = new Payload(JOSE_LEMA_ID, JOSE_LEMA_NAME, true);

  private static ValidatorFactory validatorFactory;
  private static Validator validator;

  @BeforeAll
  static void createValidator() {
    validatorFactory = Validation.buildDefaultValidatorFactory();
    validator = validatorFactory.getValidator();
  }

  @AfterAll
  static void closeValidatorFactory() {
    validatorFactory.close();
  }

  @Test
  void toRevisionCopiesCustomerStateAndEventIdentity() {
    CustomerEventEnvelope deactivated = joseLemaDeactivated();

    CustomerRevision revision = deactivated.toRevision();

    assertThat(revision)
        .isEqualTo(
            new CustomerRevision(
                JOSE_LEMA_ID,
                DEACTIVATED_VERSION,
                JOSE_LUIS_LEMA_NAME,
                false,
                DEACTIVATED_EVENT_ID));
  }

  @ParameterizedTest
  @MethodSource("contractCompliantEnvelopes")
  void contractCompliantEnvelopeHasNoViolations(CustomerEventEnvelope envelope) {
    Set<ConstraintViolation<CustomerEventEnvelope>> violations = validator.validate(envelope);

    assertThat(violations).isEmpty();
  }

  @ParameterizedTest
  @MethodSource("contractViolations")
  void envelopeBreakingContractHasExactlyOneViolation(
      CustomerEventEnvelope envelope, String property, Class<? extends Annotation> constraint) {
    Set<ConstraintViolation<CustomerEventEnvelope>> violations = validator.validate(envelope);

    assertThat(violations)
        .extracting(
            violation -> violation.getPropertyPath().toString(),
            violation -> violation.getConstraintDescriptor().getAnnotation().annotationType())
        .containsExactly(tuple(property, constraint));
  }

  static Stream<Arguments> contractCompliantEnvelopes() {
    return Stream.of(
        arguments(named("CustomerCreated of Jose Lema", joseLemaCreatedNamed(JOSE_LEMA_NAME))),
        arguments(named("CustomerDeactivated of Jose Lema", joseLemaDeactivated())),
        arguments(
            named(
                "name of 100 characters",
                joseLemaCreatedNamed(
                    NAME_CHARACTER.repeat(CustomerEventEnvelope.NAME_MAX_LENGTH)))));
  }

  static Stream<Arguments> contractViolations() {
    return Stream.of(
        arguments(
            named(
                "missing eventId",
                new CustomerEventEnvelope(
                    null, CUSTOMER_CREATED, JOSE_LEMA_ID, CREATED_VERSION, JOSE_LEMA_PAYLOAD)),
            "eventId",
            NotNull.class),
        arguments(
            named(
                "unknown type",
                new CustomerEventEnvelope(
                    CREATED_EVENT_ID,
                    UNKNOWN_TYPE,
                    JOSE_LEMA_ID,
                    CREATED_VERSION,
                    JOSE_LEMA_PAYLOAD)),
            "type",
            Pattern.class),
        arguments(
            named(
                "missing aggregateId",
                new CustomerEventEnvelope(
                    CREATED_EVENT_ID, CUSTOMER_CREATED, null, CREATED_VERSION, JOSE_LEMA_PAYLOAD)),
            "aggregateId",
            NotNull.class),
        arguments(
            named(
                "version zero",
                new CustomerEventEnvelope(
                    CREATED_EVENT_ID,
                    CUSTOMER_CREATED,
                    JOSE_LEMA_ID,
                    ZERO_VERSION,
                    JOSE_LEMA_PAYLOAD)),
            "version",
            Positive.class),
        arguments(
            named(
                "missing payload",
                new CustomerEventEnvelope(
                    CREATED_EVENT_ID, CUSTOMER_CREATED, JOSE_LEMA_ID, CREATED_VERSION, null)),
            "payload",
            NotNull.class),
        arguments(
            named("blank name", joseLemaCreatedNamed(BLANK_NAME)), "payload.name", NotBlank.class),
        arguments(
            named(
                "name of 101 characters",
                joseLemaCreatedNamed(
                    NAME_CHARACTER.repeat(CustomerEventEnvelope.NAME_MAX_LENGTH + 1))),
            "payload.name",
            Size.class),
        arguments(
            named(
                "payload of Marianela Montalvo",
                new CustomerEventEnvelope(
                    CREATED_EVENT_ID,
                    CUSTOMER_CREATED,
                    JOSE_LEMA_ID,
                    CREATED_VERSION,
                    new Payload(MARIANELA_MONTALVO_ID, MARIANELA_MONTALVO_NAME, true))),
            "payloadOfAggregate",
            AssertTrue.class));
  }

  private static CustomerEventEnvelope joseLemaCreatedNamed(String name) {
    return new CustomerEventEnvelope(
        CREATED_EVENT_ID,
        CUSTOMER_CREATED,
        JOSE_LEMA_ID,
        CREATED_VERSION,
        new Payload(JOSE_LEMA_ID, name, true));
  }

  private static CustomerEventEnvelope joseLemaDeactivated() {
    return new CustomerEventEnvelope(
        DEACTIVATED_EVENT_ID,
        CUSTOMER_DEACTIVATED,
        JOSE_LEMA_ID,
        DEACTIVATED_VERSION,
        new Payload(JOSE_LEMA_ID, JOSE_LUIS_LEMA_NAME, false));
  }
}
