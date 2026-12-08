package com.samuelcuti.corebanking.account.application.service;

import com.samuelcuti.corebanking.account.application.port.in.GenerateAccountStatementUseCase;
import com.samuelcuti.corebanking.account.application.port.out.AccountStatementRepository;
import com.samuelcuti.corebanking.account.application.port.out.CustomerSnapshotRepository;
import com.samuelcuti.corebanking.account.domain.exception.CustomerNotFoundException;
import com.samuelcuti.corebanking.account.domain.model.AccountStatement;
import com.samuelcuti.corebanking.account.domain.model.CustomerSnapshot;
import com.samuelcuti.corebanking.account.domain.model.ReportPeriod;
import java.util.UUID;
import org.springframework.context.annotation.ProxyType;
import org.springframework.context.annotation.Proxyable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@Proxyable(ProxyType.INTERFACES)
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
final class AccountStatementService implements GenerateAccountStatementUseCase {

  private final CustomerSnapshotRepository customerSnapshotRepository;
  private final AccountStatementRepository accountStatementRepository;

  AccountStatementService(
      CustomerSnapshotRepository customerSnapshotRepository,
      AccountStatementRepository accountStatementRepository) {
    this.customerSnapshotRepository = customerSnapshotRepository;
    this.accountStatementRepository = accountStatementRepository;
  }

  @Override
  public AccountStatement generate(UUID customerId, ReportPeriod period) {
    CustomerSnapshot customer = findCustomer(customerId);
    return new AccountStatement(
        customer.customerId(),
        customer.name(),
        period,
        accountStatementRepository.findAccountsOf(customerId, period));
  }

  private CustomerSnapshot findCustomer(UUID customerId) {
    return customerSnapshotRepository
        .findById(customerId)
        .orElseThrow(() -> new CustomerNotFoundException(customerId));
  }
}
