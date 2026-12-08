package com.samuelcuti.corebanking.customer.application.port.in;

import com.samuelcuti.corebanking.customer.domain.model.Customer;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface ListCustomersUseCase {

  Page<Customer> list(Pageable pageable);
}
