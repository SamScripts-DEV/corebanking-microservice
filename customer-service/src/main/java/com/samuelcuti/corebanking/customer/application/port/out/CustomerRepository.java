package com.samuelcuti.corebanking.customer.application.port.out;

import com.samuelcuti.corebanking.customer.domain.model.Customer;
import com.samuelcuti.corebanking.customer.domain.model.Identification;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface CustomerRepository {

  Customer save(Customer customer);

  Optional<Customer> findByCustomerId(UUID customerId);

  boolean existsByIdentification(Identification identification);

  Page<Customer> findAll(Pageable pageable);
}
