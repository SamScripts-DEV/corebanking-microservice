package com.samuelcuti.corebanking.account.infrastructure.adapter.in.web;

import com.samuelcuti.corebanking.account.domain.model.AccountType;
import java.util.Map;

final class AccountTypeNames {

  static final String ACCEPTED_NAMES = "^(SAVINGS|Ahorros?|CHECKING|Corriente)$";

  private static final Map<String, AccountType> ACCOUNT_TYPES_BY_NAME =
      Map.of(
          "SAVINGS", AccountType.SAVINGS,
          "Ahorro", AccountType.SAVINGS,
          "Ahorros", AccountType.SAVINGS,
          "CHECKING", AccountType.CHECKING,
          "Corriente", AccountType.CHECKING);
  private static final String UNSUPPORTED_NAME_MESSAGE = "Unsupported account type name: %s";

  private AccountTypeNames() {}

  static AccountType toAccountType(String name) {
    AccountType accountType = ACCOUNT_TYPES_BY_NAME.get(name);
    if (accountType == null) {
      throw new IllegalArgumentException(UNSUPPORTED_NAME_MESSAGE.formatted(name));
    }
    return accountType;
  }
}
