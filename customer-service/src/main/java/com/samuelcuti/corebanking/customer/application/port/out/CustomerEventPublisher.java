package com.samuelcuti.corebanking.customer.application.port.out;

import com.samuelcuti.corebanking.customer.domain.model.Customer;

public interface CustomerEventPublisher {

  void publishCreated(Customer customer);

  void publishUpdated(Customer customer);

  void publishDeactivated(Customer customer);
}
