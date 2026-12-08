package com.samuelcuti.corebanking.customer.infrastructure.adapter.out.persistence;

import com.samuelcuti.corebanking.customer.application.port.out.CustomerRepository;
import com.samuelcuti.corebanking.customer.domain.exception.ConcurrentCustomerUpdateException;
import com.samuelcuti.corebanking.customer.domain.exception.IdentificationAlreadyExistsException;
import com.samuelcuti.corebanking.customer.domain.model.Customer;
import com.samuelcuti.corebanking.customer.domain.model.Identification;
import java.util.Optional;
import java.util.UUID;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Component;

@Component
final class CustomerPersistenceAdapter implements CustomerRepository {

  private static final String UNIQUE_IDENTIFICATION_CONSTRAINT = "uk_person_identification";

  private final CustomerJpaRepository customerJpaRepository;

  CustomerPersistenceAdapter(CustomerJpaRepository customerJpaRepository) {
    this.customerJpaRepository = customerJpaRepository;
  }

  @Override
  public Customer save(Customer customer) {
    try {
      return customerJpaRepository.saveAndFlush(customer);
    } catch (OptimisticLockingFailureException _) {
      throw new ConcurrentCustomerUpdateException(customer.customerId());
    } catch (DataIntegrityViolationException exception) {
      if (violatesUniqueIdentification(exception)) {
        throw new IdentificationAlreadyExistsException(customer.identification());
      }
      throw exception;
    }
  }

  @Override
  public Optional<Customer> findByCustomerId(UUID customerId) {
    return customerJpaRepository.findByCustomerId(customerId);
  }

  @Override
  public boolean existsByIdentification(Identification identification) {
    return customerJpaRepository.existsByIdentificationNumber(identification.number());
  }

  @Override
  public Page<Customer> findAll(Pageable pageable) {
    return customerJpaRepository.findAll(pageable);
  }

  private static boolean violatesUniqueIdentification(DataIntegrityViolationException exception) {
    return exception.getCause() instanceof ConstraintViolationException violation
        && UNIQUE_IDENTIFICATION_CONSTRAINT.equals(violation.getConstraintName());
  }
}
