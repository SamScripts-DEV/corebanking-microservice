package com.samuelcuti.corebanking.account.application.port.out;

import com.samuelcuti.corebanking.account.domain.model.ReportPeriod;
import java.util.List;
import java.util.UUID;

public interface AccountStatementRepository {

  List<StatementAccount> findAccountsOf(UUID customerId, ReportPeriod period);
}
