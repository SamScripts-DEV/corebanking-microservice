package com.samuelcuti.corebanking.account.application.port.in;

import com.samuelcuti.corebanking.account.domain.model.CustomerRevision;

public interface SynchronizeCustomerUseCase {

  void synchronize(CustomerRevision revision);
}
