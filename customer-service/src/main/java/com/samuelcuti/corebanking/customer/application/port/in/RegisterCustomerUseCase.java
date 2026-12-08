package com.samuelcuti.corebanking.customer.application.port.in;

import com.samuelcuti.corebanking.customer.domain.model.Customer;

public interface RegisterCustomerUseCase {

  Customer register(RegisterCustomerCommand command);
}
