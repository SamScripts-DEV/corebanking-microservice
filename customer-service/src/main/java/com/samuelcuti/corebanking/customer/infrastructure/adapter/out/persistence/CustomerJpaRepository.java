package com.samuelcuti.corebanking.customer.infrastructure.adapter.out.persistence;

import com.samuelcuti.corebanking.customer.domain.model.Customer;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface CustomerJpaRepository extends JpaRepository<Customer, Long> {

  Optional<Customer> findByCustomerId(UUID customerId);

  boolean existsByIdentificationNumber(String number);
}
