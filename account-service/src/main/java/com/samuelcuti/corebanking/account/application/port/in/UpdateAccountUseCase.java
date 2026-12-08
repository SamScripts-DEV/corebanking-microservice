package com.samuelcuti.corebanking.account.application.port.in;

import com.samuelcuti.corebanking.account.domain.model.Account;

public interface UpdateAccountUseCase {

  Account update(UpdateAccountCommand command);
}
