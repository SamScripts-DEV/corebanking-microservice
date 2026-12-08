package com.samuelcuti.corebanking.account.application.port.out;

import com.samuelcuti.corebanking.account.domain.model.Account;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface AccountRepository {

  Account save(Account account);

  Optional<Account> findByAccountNumber(String accountNumber);

  Optional<Account> findLockedByAccountNumber(String accountNumber);

  boolean existsByAccountNumber(String accountNumber);

  Page<Account> findAll(Pageable pageable);
}
