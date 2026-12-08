package com.samuelcuti.corebanking.customer.infrastructure.adapter.in.web;

import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.JOSE_LEMA_ADDRESS;
import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.JOSE_LEMA_AGE;
import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.JOSE_LEMA_GENDER;
import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.JOSE_LEMA_IDENTIFICATION;
import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.JOSE_LEMA_NAME;
import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.JOSE_LEMA_PHONE;
import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.MARIANELA_MONTALVO_ADDRESS;
import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.MARIANELA_MONTALVO_AGE;
import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.MARIANELA_MONTALVO_GENDER;
import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.MARIANELA_MONTALVO_IDENTIFICATION;
import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.MARIANELA_MONTALVO_NAME;
import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.MARIANELA_MONTALVO_PHONE;
import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.aCustomer;
import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.aMarianelaMontalvo;
import static com.samuelcuti.corebanking.customer.infrastructure.adapter.in.web.CustomerRequestTestBuilder.JOSE_LEMA_PASSWORD;
import static com.samuelcuti.corebanking.customer.infrastructure.adapter.in.web.CustomerRequestTestBuilder.aJoseLemaRequest;
import static com.samuelcuti.corebanking.customer.infrastructure.adapter.in.web.CustomerRequestTestBuilder.anEmptyRequest;
import static org.assertj.core.api.Assertions.assertThat;

import com.samuelcuti.corebanking.customer.application.port.in.RegisterCustomerCommand;
import com.samuelcuti.corebanking.customer.application.port.in.ReplaceCustomerCommand;
import com.samuelcuti.corebanking.customer.application.port.in.UpdateCustomerCommand;
import com.samuelcuti.corebanking.customer.domain.model.Customer;
import java.lang.reflect.RecordComponent;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class CustomerWebMapperTest {

  private static final UUID JOSE_LEMA_CUSTOMER_ID =
      UUID.fromString("8d3f6b2a-5c7e-4f19-a0b4-6e2d9c7f1a35");
  private static final int RELOCATED_AGE = 36;
  private static final String RELOCATED_ADDRESS = "13 junio y Equinoccial";
  private static final String NEW_PASSWORD = "5678";
  private static final String PASSWORD_COMPONENT = "password";
  private static final String PASSWORD_HASH_COMPONENT = "passwordHash";

  @Test
  void toRegisterCommandCopiesEveryRequestField() {
    CustomerRequest joseLema = aJoseLemaRequest().build();

    RegisterCustomerCommand command = CustomerWebMapper.toRegisterCommand(joseLema);

    assertThat(command)
        .isEqualTo(
            new RegisterCustomerCommand(
                JOSE_LEMA_NAME,
                JOSE_LEMA_GENDER,
                JOSE_LEMA_AGE,
                JOSE_LEMA_IDENTIFICATION,
                JOSE_LEMA_ADDRESS,
                JOSE_LEMA_PHONE,
                JOSE_LEMA_PASSWORD));
  }

  @Test
  void toReplaceCommandTakesCustomerIdFromPathAndEveryRequestField() {
    CustomerRequest joseLema = aJoseLemaRequest().build();

    ReplaceCustomerCommand command =
        CustomerWebMapper.toReplaceCommand(JOSE_LEMA_CUSTOMER_ID, joseLema);

    assertThat(command)
        .isEqualTo(
            new ReplaceCustomerCommand(
                JOSE_LEMA_CUSTOMER_ID,
                JOSE_LEMA_NAME,
                JOSE_LEMA_GENDER,
                JOSE_LEMA_AGE,
                JOSE_LEMA_IDENTIFICATION,
                JOSE_LEMA_ADDRESS,
                JOSE_LEMA_PHONE,
                JOSE_LEMA_PASSWORD));
  }

  @Test
  void toUpdateCommandKeepsAbsentFieldsAsNull() {
    CustomerPatchRequest relocation =
        anEmptyRequest()
            .withAge(RELOCATED_AGE)
            .withAddress(RELOCATED_ADDRESS)
            .withPassword(NEW_PASSWORD)
            .buildPatch();

    UpdateCustomerCommand command =
        CustomerWebMapper.toUpdateCommand(JOSE_LEMA_CUSTOMER_ID, relocation);

    assertThat(command)
        .isEqualTo(
            new UpdateCustomerCommand(
                JOSE_LEMA_CUSTOMER_ID,
                null,
                null,
                RELOCATED_AGE,
                null,
                RELOCATED_ADDRESS,
                null,
                NEW_PASSWORD));
  }

  @Test
  void toResponseExposesIdentificationNumberOfActiveCustomer() {
    Customer marianela = aMarianelaMontalvo().build();

    CustomerResponse response = CustomerWebMapper.toResponse(marianela);

    assertThat(response)
        .isEqualTo(
            new CustomerResponse(
                marianela.customerId(),
                MARIANELA_MONTALVO_NAME,
                MARIANELA_MONTALVO_GENDER,
                MARIANELA_MONTALVO_AGE,
                MARIANELA_MONTALVO_IDENTIFICATION,
                MARIANELA_MONTALVO_ADDRESS,
                MARIANELA_MONTALVO_PHONE,
                true));
  }

  @Test
  void toResponseReflectsDeactivatedCustomer() {
    Customer joseLema = aCustomer().build();
    joseLema.deactivate();

    CustomerResponse response = CustomerWebMapper.toResponse(joseLema);

    assertThat(response.customerId()).isEqualTo(joseLema.customerId());
    assertThat(response.active()).isFalse();
  }

  @Test
  void responseDeclaresNoPasswordComponent() {
    RecordComponent[] components = CustomerResponse.class.getRecordComponents();

    assertThat(components)
        .extracting(RecordComponent::getName)
        .doesNotContain(PASSWORD_COMPONENT, PASSWORD_HASH_COMPONENT);
  }
}
