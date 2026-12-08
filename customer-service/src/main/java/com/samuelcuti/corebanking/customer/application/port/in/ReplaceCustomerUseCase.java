package com.samuelcuti.corebanking.customer.application.port.in;

import com.samuelcuti.corebanking.customer.domain.model.Customer;

public interface ReplaceCustomerUseCase {

  Customer replace(ReplaceCustomerCommand command);
}
