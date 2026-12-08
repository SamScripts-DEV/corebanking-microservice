package com.samuelcuti.corebanking.account.domain.model;

import java.util.List;
import java.util.UUID;

public record AccountStatement(
    UUID customerId, String customerName, ReportPeriod period, List<StatementAccount> accounts) {

  public AccountStatement {
    accounts = List.copyOf(accounts);
  }
}
