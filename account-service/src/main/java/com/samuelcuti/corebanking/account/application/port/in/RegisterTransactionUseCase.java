package com.samuelcuti.corebanking.account.application.port.in;

import com.samuelcuti.corebanking.account.domain.model.Transaction;

public interface RegisterTransactionUseCase {

  Transaction register(RegisterTransactionCommand command);
}
