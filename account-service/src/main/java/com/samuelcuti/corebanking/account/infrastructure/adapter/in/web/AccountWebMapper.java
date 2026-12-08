package com.samuelcuti.corebanking.account.infrastructure.adapter.in.web;

import com.samuelcuti.corebanking.account.application.port.in.OpenAccountCommand;
import com.samuelcuti.corebanking.account.application.port.in.ReplaceAccountCommand;
import com.samuelcuti.corebanking.account.application.port.in.UpdateAccountCommand;
import com.samuelcuti.corebanking.account.domain.model.Account;
import com.samuelcuti.corebanking.account.domain.model.AccountType;

final class AccountWebMapper {

  private AccountWebMapper() {}

  static OpenAccountCommand toOpenCommand(AccountRequest request) {
    return new OpenAccountCommand(
        request.accountNumber(),
        AccountTypeNames.toAccountType(request.type()),
        request.initialBalance(),
        request.customerId());
  }

  static ReplaceAccountCommand toReplaceCommand(
      String accountNumber, AccountReplaceRequest request) {
    return new ReplaceAccountCommand(
        accountNumber, AccountTypeNames.toAccountType(request.type()), request.initialBalance());
  }

  static UpdateAccountCommand toUpdateCommand(String accountNumber, AccountPatchRequest request) {
    return new UpdateAccountCommand(
        accountNumber, toAccountTypeIfPresent(request.type()), request.initialBalance());
  }

  static AccountResponse toResponse(Account account) {
    return new AccountResponse(
        account.accountNumber(),
        account.type(),
        account.initialBalance(),
        account.availableBalance(),
        account.customerId(),
        account.active());
  }

  private static AccountType toAccountTypeIfPresent(String name) {
    return name == null ? null : AccountTypeNames.toAccountType(name);
  }
}
