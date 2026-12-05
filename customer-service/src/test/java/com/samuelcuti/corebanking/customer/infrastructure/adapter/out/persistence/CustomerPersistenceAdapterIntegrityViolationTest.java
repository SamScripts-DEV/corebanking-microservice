package com.samuelcuti.corebanking.customer.infrastructure.adapter.out.persistence;

import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.aCustomer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import com.samuelcuti.corebanking.customer.domain.model.Customer;
import java.sql.SQLException;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

class CustomerPersistenceAdapterIntegrityViolationTest {

  private static final String VIOLATION_MESSAGE = "integrity violation";
  private static final String AGE_CHECK_CONSTRAINT = "ck_person_age";

  private final CustomerJpaRepository customerJpaRepository = mock(CustomerJpaRepository.class);
  private final CustomerPersistenceAdapter adapter =
      new CustomerPersistenceAdapter(customerJpaRepository);

  @Test
  void saveRethrowsViolationOfAnotherConstraint() {
    Customer joseLema = aCustomer().build();
    DataIntegrityViolationException ageViolation =
        new DataIntegrityViolationException(
            VIOLATION_MESSAGE,
            new ConstraintViolationException(
                VIOLATION_MESSAGE, new SQLException(VIOLATION_MESSAGE), AGE_CHECK_CONSTRAINT));
    given(customerJpaRepository.saveAndFlush(joseLema)).willThrow(ageViolation);

    Throwable thrown = catchThrowable(() -> adapter.save(joseLema));

    assertThat(thrown).isSameAs(ageViolation);
  }

  @Test
  void saveRethrowsViolationWithoutConstraintDetails() {
    Customer joseLema = aCustomer().build();
    DataIntegrityViolationException violation =
        new DataIntegrityViolationException(VIOLATION_MESSAGE);
    given(customerJpaRepository.saveAndFlush(joseLema)).willThrow(violation);

    Throwable thrown = catchThrowable(() -> adapter.save(joseLema));

    assertThat(thrown).isSameAs(violation);
  }
}
