package com.samuelcuti.corebanking.account.application.port.in;

import java.util.UUID;

public interface ReverseTransactionUseCase {

  void reverse(UUID transactionId);
}
