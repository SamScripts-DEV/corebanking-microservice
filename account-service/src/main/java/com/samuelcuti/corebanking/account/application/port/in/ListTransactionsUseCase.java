package com.samuelcuti.corebanking.account.application.port.in;

import com.samuelcuti.corebanking.account.domain.model.Transaction;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface ListTransactionsUseCase {

  Page<Transaction> list(Pageable pageable);

  Page<Transaction> listByAccount(String accountNumber, Pageable pageable);
}
