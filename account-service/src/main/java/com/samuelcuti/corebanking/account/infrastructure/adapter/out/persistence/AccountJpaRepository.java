package com.samuelcuti.corebanking.account.infrastructure.adapter.out.persistence;

import com.samuelcuti.corebanking.account.domain.model.Account;
import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import java.util.Optional;
import org.hibernate.jpa.SpecHints;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.QueryHints;

interface AccountJpaRepository extends JpaRepository<Account, Long> {

  Optional<Account> findByAccountNumber(String accountNumber);

  boolean existsByAccountNumber(String accountNumber);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @QueryHints(
      @QueryHint(
          name = SpecHints.HINT_SPEC_LOCK_TIMEOUT,
          value = AccountPersistenceAdapter.LOCK_TIMEOUT_MILLIS))
  Optional<Account> findLockedByAccountNumber(String accountNumber);
}
