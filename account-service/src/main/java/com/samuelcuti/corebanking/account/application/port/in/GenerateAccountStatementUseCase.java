package com.samuelcuti.corebanking.account.application.port.in;

import com.samuelcuti.corebanking.account.domain.model.AccountStatement;
import com.samuelcuti.corebanking.account.domain.model.ReportPeriod;
import java.util.UUID;

public interface GenerateAccountStatementUseCase {

  AccountStatement generate(UUID customerId, ReportPeriod period);
}
