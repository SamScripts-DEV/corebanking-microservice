package com.samuelcuti.corebanking.account.application.port.in;

import com.samuelcuti.corebanking.account.domain.model.Transaction;
import java.util.UUID;

public interface GetTransactionUseCase {

  Transaction get(UUID transactionId);
}
