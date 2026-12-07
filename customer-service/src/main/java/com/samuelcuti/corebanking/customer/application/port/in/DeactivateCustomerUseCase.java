package com.samuelcuti.corebanking.customer.application.port.in;

import java.util.UUID;

public interface DeactivateCustomerUseCase {

  void deactivate(UUID customerId);
}
