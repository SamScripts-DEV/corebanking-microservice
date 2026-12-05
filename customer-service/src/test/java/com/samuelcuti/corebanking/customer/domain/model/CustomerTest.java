package com.samuelcuti.corebanking.customer.domain.model;

import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.JOSE_LEMA_ADDRESS;
import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.JOSE_LEMA_AGE;
import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.JOSE_LEMA_GENDER;
import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.JOSE_LEMA_IDENTIFICATION;
import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.JOSE_LEMA_NAME;
import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.JOSE_LEMA_PASSWORD_HASH;
import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.JOSE_LEMA_PHONE;
import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.MARIANELA_MONTALVO_ADDRESS;
import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.MARIANELA_MONTALVO_AGE;
import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.MARIANELA_MONTALVO_GENDER;
import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.MARIANELA_MONTALVO_IDENTIFICATION;
import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.MARIANELA_MONTALVO_NAME;
import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.MARIANELA_MONTALVO_PHONE;
import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.aCustomer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import com.samuelcuti.corebanking.customer.domain.exception.CustomerInactiveException;
import com.samuelcuti.corebanking.customer.domain.exception.InvalidAgeException;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class CustomerTest {

  private static final long INITIAL_VERSION = 1L;
  private static final long VERSION_AFTER_ONE_CHANGE = 2L;
  private static final int MIN_AGE = 18;
  private static final int MAX_AGE = 120;
  private static final int UNDERAGE = 17;
  private static final int OVER_MAX_AGE = 121;
  private static final String INVALID_AGE_CODE = "INVALID_AGE";
  private static final String CUSTOMER_INACTIVE_CODE = "CUSTOMER_INACTIVE";
  private static final String NEW_PASSWORD_HASH =
      "$2a$10$JoseLemaFakeSalt678901JoseLemaFakeHashNotARealBcrypt2";

  @Test
  void registerCreatesActiveCustomerAtVersionOneWithGivenData() {
    Customer customer = aCustomer().build();

    assertThat(customer.customerId()).isNotNull();
    assertThat(customer.active()).isTrue();
    assertThat(customer.version()).isEqualTo(INITIAL_VERSION);
    assertThat(customer.passwordHash()).isEqualTo(JOSE_LEMA_PASSWORD_HASH);
    assertThat(personalDataOf(customer)).containsExactlyElementsOf(joseLemaPersonalData());
  }

  @ParameterizedTest
  @ValueSource(ints = {UNDERAGE, OVER_MAX_AGE})
  void registerRejectsAgeOutsideAdultRange(int age) {
    CustomerTestBuilder customerWithInvalidAge = aCustomer().withAge(age);

    InvalidAgeException exception =
        catchThrowableOfType(InvalidAgeException.class, customerWithInvalidAge::build);

    assertThat(exception.errorCode()).isEqualTo(INVALID_AGE_CODE);
    assertThat(exception.messageArguments()).containsExactly(String.valueOf(age));
  }

  @ParameterizedTest
  @ValueSource(ints = {MIN_AGE, MAX_AGE})
  void registerAcceptsAgeAtRangeBoundaries(int age) {
    Customer customer = aCustomer().withAge(age).build();

    assertThat(customer.age()).isEqualTo(age);
  }

  @Test
  void updateProfileReplacesPersonalDataAndIncrementsVersion() {
    Customer customer = aCustomer().build();

    updateToMarianelaMontalvo(customer, MARIANELA_MONTALVO_AGE);

    assertThat(personalDataOf(customer))
        .containsExactly(
            MARIANELA_MONTALVO_NAME,
            MARIANELA_MONTALVO_GENDER,
            MARIANELA_MONTALVO_AGE,
            new Identification(MARIANELA_MONTALVO_IDENTIFICATION),
            MARIANELA_MONTALVO_ADDRESS,
            MARIANELA_MONTALVO_PHONE);
    assertThat(customer.version()).isEqualTo(VERSION_AFTER_ONE_CHANGE);
  }

  @Test
  void updateProfileWithInvalidAgeKeepsPreviousDataAndVersion() {
    Customer customer = aCustomer().build();

    InvalidAgeException exception =
        catchThrowableOfType(
            InvalidAgeException.class, () -> updateToMarianelaMontalvo(customer, UNDERAGE));

    assertThat(exception.errorCode()).isEqualTo(INVALID_AGE_CODE);
    assertThat(personalDataOf(customer)).containsExactlyElementsOf(joseLemaPersonalData());
    assertThat(customer.version()).isEqualTo(INITIAL_VERSION);
  }

  @Test
  void changePasswordReplacesHashAndIncrementsVersion() {
    Customer customer = aCustomer().build();

    customer.changePassword(NEW_PASSWORD_HASH);

    assertThat(customer.passwordHash()).isEqualTo(NEW_PASSWORD_HASH);
    assertThat(customer.version()).isEqualTo(VERSION_AFTER_ONE_CHANGE);
  }

  @Test
  void deactivateMarksCustomerInactiveAndIncrementsVersion() {
    Customer customer = aCustomer().build();

    customer.deactivate();

    assertThat(customer.active()).isFalse();
    assertThat(customer.version()).isEqualTo(VERSION_AFTER_ONE_CHANGE);
  }

  @Test
  void deactivateFailsWhenCustomerIsAlreadyInactive() {
    Customer customer = inactiveCustomer();

    CustomerInactiveException exception =
        catchThrowableOfType(CustomerInactiveException.class, customer::deactivate);

    assertThat(exception.errorCode()).isEqualTo(CUSTOMER_INACTIVE_CODE);
    assertThat(exception.messageArguments()).containsExactly(customer.customerId().toString());
    assertThat(customer.active()).isFalse();
    assertThat(customer.version()).isEqualTo(VERSION_AFTER_ONE_CHANGE);
  }

  @Test
  void updateProfileFailsWhenCustomerIsInactive() {
    Customer customer = inactiveCustomer();

    CustomerInactiveException exception =
        catchThrowableOfType(
            CustomerInactiveException.class,
            () -> updateToMarianelaMontalvo(customer, MARIANELA_MONTALVO_AGE));

    assertThat(exception.errorCode()).isEqualTo(CUSTOMER_INACTIVE_CODE);
    assertThat(personalDataOf(customer)).containsExactlyElementsOf(joseLemaPersonalData());
    assertThat(customer.version()).isEqualTo(VERSION_AFTER_ONE_CHANGE);
  }

  @Test
  void changePasswordFailsWhenCustomerIsInactive() {
    Customer customer = inactiveCustomer();

    CustomerInactiveException exception =
        catchThrowableOfType(
            CustomerInactiveException.class, () -> customer.changePassword(NEW_PASSWORD_HASH));

    assertThat(exception.errorCode()).isEqualTo(CUSTOMER_INACTIVE_CODE);
    assertThat(customer.passwordHash()).isEqualTo(JOSE_LEMA_PASSWORD_HASH);
    assertThat(customer.version()).isEqualTo(VERSION_AFTER_ONE_CHANGE);
  }

  @Test
  void customerIsEqualToItself() {
    Customer customer = aCustomer().build();

    boolean equalToItself = customer.equals(customer);

    assertThat(equalToItself).isTrue();
  }

  @Test
  void transientCustomersWithSameDataAreNotEqual() {
    Customer first = aCustomer().build();
    Customer second = aCustomer().build();

    assertThat(first).isNotEqualTo(second);
  }

  @Test
  void customerIsNotEqualToObjectOfAnotherType() {
    Customer customer = aCustomer().build();

    assertThat(customer).isNotEqualTo(customer.identification());
  }

  @Test
  void hashCodeIsTheSameRegardlessOfState() {
    Customer activeJoseLema = aCustomer().build();
    Customer inactiveJoseLema = inactiveCustomer();

    assertThat(activeJoseLema).hasSameHashCodeAs(inactiveJoseLema);
  }

  private static Customer inactiveCustomer() {
    Customer customer = aCustomer().build();
    customer.deactivate();
    return customer;
  }

  private static void updateToMarianelaMontalvo(Customer customer, int age) {
    customer.updateProfile(
        MARIANELA_MONTALVO_NAME,
        MARIANELA_MONTALVO_GENDER,
        age,
        new Identification(MARIANELA_MONTALVO_IDENTIFICATION),
        MARIANELA_MONTALVO_ADDRESS,
        MARIANELA_MONTALVO_PHONE);
  }

  private static List<Object> personalDataOf(Customer customer) {
    return List.of(
        customer.name(),
        customer.gender(),
        customer.age(),
        customer.identification(),
        customer.address(),
        customer.phone());
  }

  private static List<Object> joseLemaPersonalData() {
    return List.of(
        JOSE_LEMA_NAME,
        JOSE_LEMA_GENDER,
        JOSE_LEMA_AGE,
        new Identification(JOSE_LEMA_IDENTIFICATION),
        JOSE_LEMA_ADDRESS,
        JOSE_LEMA_PHONE);
  }
}
