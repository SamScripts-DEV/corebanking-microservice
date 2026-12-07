package com.samuelcuti.corebanking.customer.application.port.in;

import com.samuelcuti.corebanking.customer.domain.model.Customer;
import java.util.UUID;

public interface GetCustomerUseCase {

  Customer get(UUID customerId);
}
