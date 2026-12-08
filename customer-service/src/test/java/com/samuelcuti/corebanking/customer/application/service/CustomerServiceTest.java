package com.samuelcuti.corebanking.customer.application.service;

import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.JOSE_LEMA_ADDRESS;
import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.JOSE_LEMA_AGE;
import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.JOSE_LEMA_GENDER;
import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.JOSE_LEMA_IDENTIFICATION;
import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.JOSE_LEMA_NAME;
import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.JOSE_LEMA_PASSWORD_HASH;
import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.JOSE_LEMA_PHONE;
import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.JUAN_OSORIO_IDENTIFICATION;
import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.MARIANELA_MONTALVO_IDENTIFICATION;
import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.aCustomer;
import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.aMarianelaMontalvo;
import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.passwordHashOf;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.AdditionalAnswers.returnsFirstArg;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.samuelcuti.corebanking.customer.application.port.in.RegisterCustomerCommand;
import com.samuelcuti.corebanking.customer.application.port.in.ReplaceCustomerCommand;
import com.samuelcuti.corebanking.customer.application.port.in.UpdateCustomerCommand;
import com.samuelcuti.corebanking.customer.application.port.out.CustomerEventPublisher;
import com.samuelcuti.corebanking.customer.application.port.out.CustomerRepository;
import com.samuelcuti.corebanking.customer.application.port.out.PasswordHasher;
import com.samuelcuti.corebanking.customer.domain.exception.CustomerInactiveException;
import com.samuelcuti.corebanking.customer.domain.exception.CustomerNotFoundException;
import com.samuelcuti.corebanking.customer.domain.exception.IdentificationAlreadyExistsException;
import com.samuelcuti.corebanking.customer.domain.exception.InvalidAgeException;
import com.samuelcuti.corebanking.customer.domain.exception.InvalidIdentificationException;
import com.samuelcuti.corebanking.customer.domain.model.Customer;
import com.samuelcuti.corebanking.customer.domain.model.Identification;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

@ExtendWith(MockitoExtension.class)
class CustomerServiceTest {

  private static final String JOSE_LEMA_PASSWORD = "1234";
  private static final String NEW_PASSWORD = "5678";
  private static final String NEW_PASSWORD_HASH =
      "$2a$10$JoseLemaFakeSalt678901JoseLemaFakeHashNotARealBcrypt2";
  private static final String CORRECTED_NAME = "Jose Luis Lema";
  private static final int RELOCATED_AGE = 36;
  private static final String RELOCATED_ADDRESS = "13 junio y Equinoccial";
  private static final String RELOCATED_PHONE = "098874587";
  private static final String WRONG_CHECK_DIGIT_IDENTIFICATION = "1712345670";
  private static final int UNDERAGE = 17;
  private static final UUID UNKNOWN_CUSTOMER_ID =
      UUID.fromString("3f1c2b7e-9a4d-4e8f-b6a1-5d2c8e9f0a17");
  private static final long INITIAL_VERSION = 1L;
  private static final long VERSION_AFTER_ONE_CHANGE = 2L;
  private static final long VERSION_AFTER_TWO_CHANGES = 3L;
  private static final String CUSTOMER_NOT_FOUND_CODE = "CUSTOMER_NOT_FOUND";
  private static final String CUSTOMER_INACTIVE_CODE = "CUSTOMER_INACTIVE";
  private static final String IDENTIFICATION_ALREADY_EXISTS_CODE = "IDENTIFICATION_ALREADY_EXISTS";
  private static final String INVALID_IDENTIFICATION_CODE = "INVALID_IDENTIFICATION";
  private static final String INVALID_AGE_CODE = "INVALID_AGE";
  private static final int FIRST_PAGE = 0;
  private static final int PAGE_SIZE = 2;
  private static final long STORED_CUSTOMERS = 2L;
  private static final String INTERNAL_ID = "id";

  @Mock private CustomerRepository customerRepository;
  @Mock private PasswordHasher passwordHasher;
  @Mock private CustomerEventPublisher customerEventPublisher;

  private CustomerService customerService;

  @BeforeEach
  void createService() {
    customerService =
        new CustomerService(customerRepository, passwordHasher, customerEventPublisher);
  }

  @Nested
  class Register {

    @Test
    void hashesPasswordAndSavesActiveCustomerAtVersionOne() {
      givenIdentificationIsAvailable(JOSE_LEMA_IDENTIFICATION);
      givenPasswordHashedAs(JOSE_LEMA_PASSWORD, JOSE_LEMA_PASSWORD_HASH);
      givenSaveReturnsItsArgument();

      Customer registered =
          customerService.register(joseLemaRegistration(JOSE_LEMA_IDENTIFICATION));

      assertThat(profileOf(registered)).containsExactlyElementsOf(joseLemaProfile());
      assertThat(registered.active()).isTrue();
      assertThat(registered.version()).isEqualTo(INITIAL_VERSION);
      assertThat(passwordHashOf(registered)).isEqualTo(JOSE_LEMA_PASSWORD_HASH);
      InOrder savedThenPublished = inOrder(customerRepository, customerEventPublisher);
      savedThenPublished.verify(customerRepository).save(registered);
      savedThenPublished.verify(customerEventPublisher).publishCreated(registered);
      verifyNoMoreInteractions(customerEventPublisher);
    }

    @Test
    void failsWithIdentificationAlreadyExistsWithoutHashingNorSaving() {
      givenIdentificationIsTaken(JOSE_LEMA_IDENTIFICATION);
      RegisterCustomerCommand duplicatedJoseLema = joseLemaRegistration(JOSE_LEMA_IDENTIFICATION);

      IdentificationAlreadyExistsException exception =
          catchThrowableOfType(
              IdentificationAlreadyExistsException.class,
              () -> customerService.register(duplicatedJoseLema));

      assertThat(exception.errorCode()).isEqualTo(IDENTIFICATION_ALREADY_EXISTS_CODE);
      assertThat(exception.messageArguments()).containsExactly(JOSE_LEMA_IDENTIFICATION);
      verifyNoInteractions(passwordHasher);
      verify(customerRepository, never()).save(any());
      verifyNoInteractions(customerEventPublisher);
    }

    @Test
    void rejectsInvalidIdentificationBeforeQueryingRepository() {
      RegisterCustomerCommand withWrongCheckDigit =
          joseLemaRegistration(WRONG_CHECK_DIGIT_IDENTIFICATION);

      InvalidIdentificationException exception =
          catchThrowableOfType(
              InvalidIdentificationException.class,
              () -> customerService.register(withWrongCheckDigit));

      assertThat(exception.errorCode()).isEqualTo(INVALID_IDENTIFICATION_CODE);
      verifyNoInteractions(customerRepository, passwordHasher, customerEventPublisher);
    }
  }

  @Nested
  class Lookup {

    @Test
    void getReturnsStoredCustomer() {
      Customer joseLema = givenStored(aCustomer().build());

      Customer found = customerService.get(joseLema.customerId());

      assertThat(found).isSameAs(joseLema);
    }

    @Test
    void getFailsWithCustomerNotFoundForUnknownCustomerId() {
      givenUnknownCustomer();

      CustomerNotFoundException exception =
          catchThrowableOfType(
              CustomerNotFoundException.class, () -> customerService.get(UNKNOWN_CUSTOMER_ID));

      assertCustomerNotFound(exception);
    }

    @Test
    void listReturnsRepositoryPageForRequestedPageable() {
      Pageable firstPageByInternalId = PageRequest.of(FIRST_PAGE, PAGE_SIZE, Sort.by(INTERNAL_ID));
      Page<Customer> storedPage =
          new PageImpl<>(
              List.of(aCustomer().build(), aMarianelaMontalvo().build()),
              firstPageByInternalId,
              STORED_CUSTOMERS);
      when(customerRepository.findAll(firstPageByInternalId)).thenReturn(storedPage);

      Page<Customer> page = customerService.list(firstPageByInternalId);

      assertThat(page).isSameAs(storedPage);
    }
  }

  @Nested
  class Replace {

    @Test
    void overwritesProfileAndPasswordRaisingVersionFromOneToThree() {
      Customer joseLema = givenStored(aCustomer().build());
      givenPasswordHashedAs(NEW_PASSWORD, NEW_PASSWORD_HASH);
      givenSaveReturnsItsArgument();

      Customer replaced =
          customerService.replace(
              relocatedJoseLema(joseLema.customerId(), JOSE_LEMA_IDENTIFICATION));

      assertThat(replaced).isSameAs(joseLema);
      assertThat(profileOf(replaced))
          .containsExactly(
              JOSE_LEMA_NAME,
              JOSE_LEMA_GENDER,
              RELOCATED_AGE,
              new Identification(JOSE_LEMA_IDENTIFICATION),
              RELOCATED_ADDRESS,
              RELOCATED_PHONE);
      assertThat(passwordHashOf(replaced)).isEqualTo(NEW_PASSWORD_HASH);
      assertThat(replaced.version()).isEqualTo(VERSION_AFTER_TWO_CHANGES);
      verifyUpdatedPublishedOnceAfterSave(replaced);
    }

    @Test
    void keepingSameIdentificationDoesNotCheckUniqueness() {
      Customer joseLema = givenStored(aCustomer().build());

      customerService.replace(relocatedJoseLema(joseLema.customerId(), JOSE_LEMA_IDENTIFICATION));

      verify(customerRepository, never()).existsByIdentification(any());
    }

    @Test
    void changingToAvailableIdentificationChecksUniquenessAndSavesIt() {
      Customer joseLema = givenStored(aCustomer().build());
      givenIdentificationIsAvailable(JUAN_OSORIO_IDENTIFICATION);

      customerService.replace(relocatedJoseLema(joseLema.customerId(), JUAN_OSORIO_IDENTIFICATION));

      assertThat(joseLema.identification())
          .isEqualTo(new Identification(JUAN_OSORIO_IDENTIFICATION));
      verify(customerRepository).save(joseLema);
    }

    @Test
    void failsWithIdentificationAlreadyExistsForMarianelaMontalvoIdentification() {
      Customer joseLema = givenStored(aCustomer().build());
      givenIdentificationIsTaken(MARIANELA_MONTALVO_IDENTIFICATION);
      ReplaceCustomerCommand withMarianelaIdentification =
          relocatedJoseLema(joseLema.customerId(), MARIANELA_MONTALVO_IDENTIFICATION);

      IdentificationAlreadyExistsException exception =
          catchThrowableOfType(
              IdentificationAlreadyExistsException.class,
              () -> customerService.replace(withMarianelaIdentification));

      assertThat(exception.errorCode()).isEqualTo(IDENTIFICATION_ALREADY_EXISTS_CODE);
      assertThat(exception.messageArguments()).containsExactly(MARIANELA_MONTALVO_IDENTIFICATION);
      assertThat(profileOf(joseLema)).containsExactlyElementsOf(joseLemaProfile());
      assertThat(joseLema.version()).isEqualTo(INITIAL_VERSION);
      verifyNoInteractions(passwordHasher);
      verify(customerRepository, never()).save(any());
      verifyNoInteractions(customerEventPublisher);
    }

    @Test
    void failsWithCustomerNotFoundForUnknownCustomerId() {
      givenUnknownCustomer();
      ReplaceCustomerCommand forUnknownCustomer =
          relocatedJoseLema(UNKNOWN_CUSTOMER_ID, JOSE_LEMA_IDENTIFICATION);

      CustomerNotFoundException exception =
          catchThrowableOfType(
              CustomerNotFoundException.class, () -> customerService.replace(forUnknownCustomer));

      assertCustomerNotFound(exception);
      verifyNoInteractions(passwordHasher);
      verify(customerRepository, never()).save(any());
      verifyNoInteractions(customerEventPublisher);
    }

    @Test
    void failsWithCustomerInactiveWithoutSaving() {
      Customer inactiveJoseLema = givenStored(inactiveJoseLema());
      ReplaceCustomerCommand forInactiveCustomer =
          relocatedJoseLema(inactiveJoseLema.customerId(), JOSE_LEMA_IDENTIFICATION);

      CustomerInactiveException exception =
          catchThrowableOfType(
              CustomerInactiveException.class, () -> customerService.replace(forInactiveCustomer));

      assertThat(exception.errorCode()).isEqualTo(CUSTOMER_INACTIVE_CODE);
      assertThat(exception.messageArguments())
          .containsExactly(inactiveJoseLema.customerId().toString());
      assertThat(inactiveJoseLema.version()).isEqualTo(VERSION_AFTER_ONE_CHANGE);
      verifyNoInteractions(passwordHasher);
      verify(customerRepository, never()).save(any());
      verifyNoInteractions(customerEventPublisher);
    }
  }

  @Nested
  class Update {

    @Test
    void withoutFieldsIsNoOpReturningSameCustomerAtVersionOne() {
      Customer joseLema = givenStored(aCustomer().build());

      Customer updated =
          customerService.update(
              new UpdateCustomerCommand(
                  joseLema.customerId(), null, null, null, null, null, null, null));

      assertThat(updated).isSameAs(joseLema);
      assertThat(updated.version()).isEqualTo(INITIAL_VERSION);
      verify(customerRepository, never()).existsByIdentification(any());
      verify(customerRepository, never()).save(any());
      verifyNoInteractions(customerEventPublisher);
      verifyNoInteractions(passwordHasher);
    }

    @Test
    void withOnlyNameChangesNameAndKeepsRestOfCustomer() {
      Customer joseLema = givenStored(aCustomer().build());
      givenSaveReturnsItsArgument();

      Customer updated =
          customerService.update(
              new UpdateCustomerCommand(
                  joseLema.customerId(), CORRECTED_NAME, null, null, null, null, null, null));

      assertThat(profileOf(updated))
          .containsExactly(
              CORRECTED_NAME,
              JOSE_LEMA_GENDER,
              JOSE_LEMA_AGE,
              new Identification(JOSE_LEMA_IDENTIFICATION),
              JOSE_LEMA_ADDRESS,
              JOSE_LEMA_PHONE);
      assertThat(passwordHashOf(updated)).isEqualTo(JOSE_LEMA_PASSWORD_HASH);
      assertThat(updated.version()).isEqualTo(VERSION_AFTER_ONE_CHANGE);
      verify(customerRepository, never()).existsByIdentification(any());
      verifyNoInteractions(passwordHasher);
      verifyUpdatedPublishedOnceAfterSave(updated);
    }

    @Test
    void withOnlyPasswordRehashesItWithoutCheckingIdentification() {
      Customer joseLema = givenStored(aCustomer().build());
      givenPasswordHashedAs(NEW_PASSWORD, NEW_PASSWORD_HASH);
      givenSaveReturnsItsArgument();

      Customer updated =
          customerService.update(
              new UpdateCustomerCommand(
                  joseLema.customerId(), null, null, null, null, null, null, NEW_PASSWORD));

      assertThat(profileOf(updated)).containsExactlyElementsOf(joseLemaProfile());
      assertThat(passwordHashOf(updated)).isEqualTo(NEW_PASSWORD_HASH);
      assertThat(updated.version()).isEqualTo(VERSION_AFTER_ONE_CHANGE);
      verify(customerRepository, never()).existsByIdentification(any());
      verifyUpdatedPublishedOnceAfterSave(updated);
    }

    @Test
    void withProfileAndPasswordRaisesVersionFromOneToThree() {
      Customer joseLema = givenStored(aCustomer().build());
      givenPasswordHashedAs(NEW_PASSWORD, NEW_PASSWORD_HASH);
      givenSaveReturnsItsArgument();

      Customer updated =
          customerService.update(
              new UpdateCustomerCommand(
                  joseLema.customerId(),
                  null,
                  null,
                  null,
                  null,
                  RELOCATED_ADDRESS,
                  null,
                  NEW_PASSWORD));

      assertThat(updated.address()).isEqualTo(RELOCATED_ADDRESS);
      assertThat(passwordHashOf(updated)).isEqualTo(NEW_PASSWORD_HASH);
      assertThat(updated.version()).isEqualTo(VERSION_AFTER_TWO_CHANGES);
      verifyUpdatedPublishedOnceAfterSave(updated);
    }

    @Test
    void failsWithIdentificationAlreadyExistsForMarianelaMontalvoIdentification() {
      Customer joseLema = givenStored(aCustomer().build());
      givenIdentificationIsTaken(MARIANELA_MONTALVO_IDENTIFICATION);
      UpdateCustomerCommand withMarianelaIdentification =
          new UpdateCustomerCommand(
              joseLema.customerId(),
              null,
              null,
              null,
              MARIANELA_MONTALVO_IDENTIFICATION,
              null,
              null,
              NEW_PASSWORD);

      IdentificationAlreadyExistsException exception =
          catchThrowableOfType(
              IdentificationAlreadyExistsException.class,
              () -> customerService.update(withMarianelaIdentification));

      assertThat(exception.errorCode()).isEqualTo(IDENTIFICATION_ALREADY_EXISTS_CODE);
      assertThat(profileOf(joseLema)).containsExactlyElementsOf(joseLemaProfile());
      assertThat(joseLema.version()).isEqualTo(INITIAL_VERSION);
      verifyNoInteractions(passwordHasher);
      verify(customerRepository, never()).save(any());
      verifyNoInteractions(customerEventPublisher);
    }

    @Test
    void failsWithCustomerNotFoundForUnknownCustomerId() {
      givenUnknownCustomer();
      UpdateCustomerCommand forUnknownCustomer =
          new UpdateCustomerCommand(
              UNKNOWN_CUSTOMER_ID, CORRECTED_NAME, null, null, null, null, null, null);

      CustomerNotFoundException exception =
          catchThrowableOfType(
              CustomerNotFoundException.class, () -> customerService.update(forUnknownCustomer));

      assertCustomerNotFound(exception);
      verify(customerRepository, never()).save(any());
      verifyNoInteractions(customerEventPublisher);
    }

    @Test
    void rejectsAgeOutsideAdultRangeWithoutSaving() {
      Customer joseLema = givenStored(aCustomer().build());
      UpdateCustomerCommand underage =
          new UpdateCustomerCommand(
              joseLema.customerId(), null, null, UNDERAGE, null, null, null, null);

      InvalidAgeException exception =
          catchThrowableOfType(InvalidAgeException.class, () -> customerService.update(underage));

      assertThat(exception.errorCode()).isEqualTo(INVALID_AGE_CODE);
      assertThat(exception.messageArguments()).containsExactly(String.valueOf(UNDERAGE));
      assertThat(joseLema.age()).isEqualTo(JOSE_LEMA_AGE);
      assertThat(joseLema.version()).isEqualTo(INITIAL_VERSION);
      verify(customerRepository, never()).save(any());
      verifyNoInteractions(customerEventPublisher);
    }
  }

  @Nested
  class Deactivate {

    @Test
    void marksCustomerInactiveAtVersionTwoAndSavesIt() {
      Customer joseLema = givenStored(aCustomer().build());
      givenSaveReturnsItsArgument();

      customerService.deactivate(joseLema.customerId());

      assertThat(joseLema.active()).isFalse();
      assertThat(joseLema.version()).isEqualTo(VERSION_AFTER_ONE_CHANGE);
      verify(customerRepository).save(joseLema);
      verify(customerEventPublisher).publishDeactivated(joseLema);
      verifyNoMoreInteractions(customerEventPublisher);
    }

    @Test
    void failsWithCustomerNotFoundForUnknownCustomerId() {
      givenUnknownCustomer();

      CustomerNotFoundException exception =
          catchThrowableOfType(
              CustomerNotFoundException.class,
              () -> customerService.deactivate(UNKNOWN_CUSTOMER_ID));

      assertCustomerNotFound(exception);
      verify(customerRepository, never()).save(any());
      verifyNoInteractions(customerEventPublisher);
    }

    @Test
    void failsWithCustomerInactiveWhenAlreadyInactiveWithoutSaving() {
      Customer inactiveJoseLema = givenStored(inactiveJoseLema());

      CustomerInactiveException exception =
          catchThrowableOfType(
              CustomerInactiveException.class,
              () -> customerService.deactivate(inactiveJoseLema.customerId()));

      assertThat(exception.errorCode()).isEqualTo(CUSTOMER_INACTIVE_CODE);
      assertThat(inactiveJoseLema.version()).isEqualTo(VERSION_AFTER_ONE_CHANGE);
      verify(customerRepository, never()).save(any());
      verifyNoInteractions(customerEventPublisher);
    }
  }

  private void verifyUpdatedPublishedOnceAfterSave(Customer customer) {
    InOrder savedThenPublished = inOrder(customerRepository, customerEventPublisher);
    savedThenPublished.verify(customerRepository).save(customer);
    savedThenPublished.verify(customerEventPublisher).publishUpdated(customer);
    verifyNoMoreInteractions(customerEventPublisher);
  }

  private Customer givenStored(Customer customer) {
    when(customerRepository.findByCustomerId(customer.customerId()))
        .thenReturn(Optional.of(customer));
    return customer;
  }

  private void givenUnknownCustomer() {
    when(customerRepository.findByCustomerId(UNKNOWN_CUSTOMER_ID)).thenReturn(Optional.empty());
  }

  private void givenIdentificationIsAvailable(String number) {
    when(customerRepository.existsByIdentification(new Identification(number))).thenReturn(false);
  }

  private void givenIdentificationIsTaken(String number) {
    when(customerRepository.existsByIdentification(new Identification(number))).thenReturn(true);
  }

  private void givenPasswordHashedAs(String rawPassword, String passwordHash) {
    when(passwordHasher.hash(rawPassword)).thenReturn(passwordHash);
  }

  private void givenSaveReturnsItsArgument() {
    when(customerRepository.save(any(Customer.class))).thenAnswer(returnsFirstArg());
  }

  private static Customer inactiveJoseLema() {
    Customer joseLema = aCustomer().build();
    joseLema.deactivate();
    return joseLema;
  }

  private static RegisterCustomerCommand joseLemaRegistration(String identification) {
    return new RegisterCustomerCommand(
        JOSE_LEMA_NAME,
        JOSE_LEMA_GENDER,
        JOSE_LEMA_AGE,
        identification,
        JOSE_LEMA_ADDRESS,
        JOSE_LEMA_PHONE,
        JOSE_LEMA_PASSWORD);
  }

  private static ReplaceCustomerCommand relocatedJoseLema(UUID customerId, String identification) {
    return new ReplaceCustomerCommand(
        customerId,
        JOSE_LEMA_NAME,
        JOSE_LEMA_GENDER,
        RELOCATED_AGE,
        identification,
        RELOCATED_ADDRESS,
        RELOCATED_PHONE,
        NEW_PASSWORD);
  }

  private static void assertCustomerNotFound(CustomerNotFoundException exception) {
    assertThat(exception.errorCode()).isEqualTo(CUSTOMER_NOT_FOUND_CODE);
    assertThat(exception.messageArguments()).containsExactly(UNKNOWN_CUSTOMER_ID.toString());
  }

  private static List<Object> profileOf(Customer customer) {
    return List.of(
        customer.name(),
        customer.gender(),
        customer.age(),
        customer.identification(),
        customer.address(),
        customer.phone());
  }

  private static List<Object> joseLemaProfile() {
    return List.of(
        JOSE_LEMA_NAME,
        JOSE_LEMA_GENDER,
        JOSE_LEMA_AGE,
        new Identification(JOSE_LEMA_IDENTIFICATION),
        JOSE_LEMA_ADDRESS,
        JOSE_LEMA_PHONE);
  }
}
