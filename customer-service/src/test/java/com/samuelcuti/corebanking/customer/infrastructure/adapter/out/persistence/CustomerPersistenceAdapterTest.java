package com.samuelcuti.corebanking.customer.infrastructure.adapter.out.persistence;

import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.JOSE_LEMA_ADDRESS;
import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.JOSE_LEMA_AGE;
import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.JOSE_LEMA_GENDER;
import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.JOSE_LEMA_IDENTIFICATION;
import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.JOSE_LEMA_NAME;
import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.JOSE_LEMA_PASSWORD_HASH;
import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.JOSE_LEMA_PHONE;
import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.JUAN_OSORIO_IDENTIFICATION;
import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.MARIANELA_MONTALVO_ADDRESS;
import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.MARIANELA_MONTALVO_AGE;
import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.MARIANELA_MONTALVO_GENDER;
import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.MARIANELA_MONTALVO_IDENTIFICATION;
import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.MARIANELA_MONTALVO_NAME;
import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.MARIANELA_MONTALVO_PHONE;
import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.aCustomer;
import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.aMarianelaMontalvo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import com.samuelcuti.corebanking.customer.PostgresTestcontainersConfiguration;
import com.samuelcuti.corebanking.customer.application.port.out.CustomerRepository;
import com.samuelcuti.corebanking.customer.domain.exception.ConcurrentCustomerUpdateException;
import com.samuelcuti.corebanking.customer.domain.exception.IdentificationAlreadyExistsException;
import com.samuelcuti.corebanking.customer.domain.model.Customer;
import com.samuelcuti.corebanking.customer.domain.model.Identification;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=validate")
@Import({PostgresTestcontainersConfiguration.class, CustomerPersistenceAdapter.class})
class CustomerPersistenceAdapterTest {

  private static final long INITIAL_VERSION = 1L;
  private static final String IDENTIFICATION_ALREADY_EXISTS_CODE = "IDENTIFICATION_ALREADY_EXISTS";
  private static final String PASSWORD_HASH_BY_CUSTOMER_ID =
      "SELECT password_hash FROM customer WHERE customer_id = :customerId";
  private static final String CUSTOMER_ID_PARAMETER = "customerId";
  private static final String CONCURRENT_UPDATE_CODE = "CONCURRENT_UPDATE";
  private static final String COMMIT_FROM_ANOTHER_TRANSACTION =
      """
      UPDATE person SET lock_version = lock_version + 1
      WHERE id = (SELECT id FROM customer WHERE customer_id = :customerId)
      """;
  private static final int FIRST_PAGE = 0;
  private static final int PAGE_SIZE = 2;
  private static final String INTERNAL_ID = "id";
  private static final String IDENTIFICATION_NUMBER = "identification.number";
  private static final long STORED_CUSTOMERS = 3L;
  private static final int EXPECTED_PAGES = 2;

  private final CustomerRepository customers;
  private final TestEntityManager entityManager;

  @Autowired
  CustomerPersistenceAdapterTest(CustomerRepository customers, TestEntityManager entityManager) {
    this.customers = customers;
    this.entityManager = entityManager;
  }

  @Test
  void savedCustomerIsReadBackFromDatabaseWithAllItsData() {
    Customer joseLema = customers.save(aCustomer().build());
    entityManager.clear();

    Customer found = customers.findByCustomerId(joseLema.customerId()).orElseThrow();

    assertThat(found).isNotSameAs(joseLema).isEqualTo(joseLema);
    assertThat(found)
        .extracting(
            Customer::name,
            Customer::gender,
            Customer::age,
            Customer::identification,
            Customer::address,
            Customer::phone,
            Customer::active,
            Customer::version)
        .containsExactly(
            JOSE_LEMA_NAME,
            JOSE_LEMA_GENDER,
            JOSE_LEMA_AGE,
            new Identification(JOSE_LEMA_IDENTIFICATION),
            JOSE_LEMA_ADDRESS,
            JOSE_LEMA_PHONE,
            true,
            INITIAL_VERSION);
    assertThat(storedPasswordHashOf(joseLema)).isEqualTo(JOSE_LEMA_PASSWORD_HASH);
  }

  @Test
  void findByCustomerIdReturnsEmptyForUnknownCustomer() {
    customers.save(aCustomer().build());

    Optional<Customer> found = customers.findByCustomerId(UUID.randomUUID());

    assertThat(found).isEmpty();
  }

  @Test
  void existsByIdentificationIsTrueForStoredIdentification() {
    customers.save(aCustomer().build());

    boolean exists = customers.existsByIdentification(new Identification(JOSE_LEMA_IDENTIFICATION));

    assertThat(exists).isTrue();
  }

  @Test
  void existsByIdentificationIsFalseForUnknownIdentification() {
    customers.save(aCustomer().build());

    boolean exists =
        customers.existsByIdentification(new Identification(MARIANELA_MONTALVO_IDENTIFICATION));

    assertThat(exists).isFalse();
  }

  @Test
  @ExtendWith(OutputCaptureExtension.class)
  void saveRejectsSecondCustomerWithSameIdentificationWithoutLoggingIt(CapturedOutput output) {
    customers.save(aCustomer().build());
    Customer duplicatedJoseLema = aCustomer().build();

    IdentificationAlreadyExistsException exception =
        catchThrowableOfType(
            IdentificationAlreadyExistsException.class, () -> customers.save(duplicatedJoseLema));

    assertThat(exception.errorCode()).isEqualTo(IDENTIFICATION_ALREADY_EXISTS_CODE);
    assertThat(exception.messageArguments()).containsExactly(JOSE_LEMA_IDENTIFICATION);
    assertThat(output.getOut()).doesNotContain(JOSE_LEMA_IDENTIFICATION);
  }

  @Test
  void saveRejectsProfileUpdateToIdentificationOfAnotherCustomer() {
    customers.save(aCustomer().build());
    Customer marianelaMontalvo = customers.save(aMarianelaMontalvo().build());
    marianelaMontalvo.updateProfile(
        MARIANELA_MONTALVO_NAME,
        MARIANELA_MONTALVO_GENDER,
        MARIANELA_MONTALVO_AGE,
        new Identification(JOSE_LEMA_IDENTIFICATION),
        MARIANELA_MONTALVO_ADDRESS,
        MARIANELA_MONTALVO_PHONE);

    IdentificationAlreadyExistsException exception =
        catchThrowableOfType(
            IdentificationAlreadyExistsException.class, () -> customers.save(marianelaMontalvo));

    assertThat(exception.errorCode()).isEqualTo(IDENTIFICATION_ALREADY_EXISTS_CODE);
    assertThat(exception.messageArguments()).containsExactly(JOSE_LEMA_IDENTIFICATION);
  }

  @Test
  void saveRejectsUpdateOfCustomerModifiedByAnotherTransaction() {
    Customer joseLema = customers.save(aCustomer().build());
    simulateCommitFromAnotherTransaction(joseLema);
    joseLema.deactivate();

    ConcurrentCustomerUpdateException exception =
        catchThrowableOfType(
            ConcurrentCustomerUpdateException.class, () -> customers.save(joseLema));

    assertThat(exception.errorCode()).isEqualTo(CONCURRENT_UPDATE_CODE);
    assertThat(exception.messageArguments()).containsExactly(joseLema.customerId().toString());
  }

  @Test
  void findAllReturnsRequestedPageSortedByInternalId() {
    Customer joseLema = customers.save(aCustomer().build());
    Customer marianelaMontalvo = customers.save(aMarianelaMontalvo().build());
    customers.save(aCustomer().withIdentification(JUAN_OSORIO_IDENTIFICATION).build());
    entityManager.clear();
    Pageable firstPageByInternalId = PageRequest.of(FIRST_PAGE, PAGE_SIZE, Sort.by(INTERNAL_ID));

    Page<Customer> page = customers.findAll(firstPageByInternalId);

    assertThat(page.getContent()).containsExactly(joseLema, marianelaMontalvo);
    assertThat(page.getTotalElements()).isEqualTo(STORED_CUSTOMERS);
    assertThat(page.getTotalPages()).isEqualTo(EXPECTED_PAGES);
  }

  @Test
  void findAllSortsByNestedIdentificationNumber() {
    Customer marianelaMontalvo = customers.save(aMarianelaMontalvo().build());
    Customer joseLema = customers.save(aCustomer().build());
    entityManager.clear();
    Pageable firstPageByIdentification =
        PageRequest.of(
            FIRST_PAGE, PAGE_SIZE, Sort.by(IDENTIFICATION_NUMBER).and(Sort.by(INTERNAL_ID)));

    Page<Customer> page = customers.findAll(firstPageByIdentification);

    assertThat(page.getContent()).containsExactly(joseLema, marianelaMontalvo);
  }

  private void simulateCommitFromAnotherTransaction(Customer customer) {
    entityManager
        .getEntityManager()
        .createNativeQuery(COMMIT_FROM_ANOTHER_TRANSACTION)
        .setParameter(CUSTOMER_ID_PARAMETER, customer.customerId())
        .executeUpdate();
  }

  private Object storedPasswordHashOf(Customer customer) {
    return entityManager
        .getEntityManager()
        .createNativeQuery(PASSWORD_HASH_BY_CUSTOMER_ID)
        .setParameter(CUSTOMER_ID_PARAMETER, customer.customerId())
        .getSingleResult();
  }
}
