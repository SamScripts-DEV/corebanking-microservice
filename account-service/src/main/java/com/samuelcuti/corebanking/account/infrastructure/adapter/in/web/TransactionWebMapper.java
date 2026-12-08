package com.samuelcuti.corebanking.account.infrastructure.adapter.in.web;

import com.samuelcuti.corebanking.account.application.port.in.CorrectTransactionCommand;
import com.samuelcuti.corebanking.account.application.port.in.RegisterTransactionCommand;
import com.samuelcuti.corebanking.account.domain.model.Transaction;
import java.util.UUID;

final class TransactionWebMapper {

  private TransactionWebMapper() {}

  static RegisterTransactionCommand toRegisterCommand(TransactionRequest request) {
    return new RegisterTransactionCommand(request.accountNumber(), request.amount());
  }

  static CorrectTransactionCommand toCorrectCommand(
      UUID transactionId, TransactionCorrectionRequest request) {
    return new CorrectTransactionCommand(transactionId, request.amount());
  }

  static TransactionResponse toResponse(Transaction transaction) {
    return new TransactionResponse(
        transaction.transactionId(),
        transaction.accountNumber(),
        transaction.type(),
        transaction.amount(),
        transaction.balanceAfter(),
        transaction.occurredAt(),
        transaction.status());
  }
}
