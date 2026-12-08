package com.samuelcuti.corebanking.account.infrastructure.adapter.in.web;

import com.samuelcuti.corebanking.account.application.port.in.CorrectTransactionUseCase;
import com.samuelcuti.corebanking.account.application.port.in.GetTransactionUseCase;
import com.samuelcuti.corebanking.account.application.port.in.ListTransactionsUseCase;
import com.samuelcuti.corebanking.account.application.port.in.RegisterTransactionUseCase;
import com.samuelcuti.corebanking.account.application.port.in.ReverseTransactionUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.data.web.PagedModel;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@Tag(name = "Transactions", description = "Deposits, withdrawals and their reversals")
@RestController
@RequestMapping(TransactionController.TRANSACTIONS_PATH)
final class TransactionController {

  static final String TRANSACTIONS_PATH = "/api/movimientos";
  private static final String TRANSACTION_ID_PATH = "/{transactionId}";
  private static final int DEFAULT_PAGE_SIZE = 20;

  private final RegisterTransactionUseCase registerTransactionUseCase;
  private final GetTransactionUseCase getTransactionUseCase;
  private final ListTransactionsUseCase listTransactionsUseCase;
  private final CorrectTransactionUseCase correctTransactionUseCase;
  private final ReverseTransactionUseCase reverseTransactionUseCase;

  TransactionController(
      RegisterTransactionUseCase registerTransactionUseCase,
      GetTransactionUseCase getTransactionUseCase,
      ListTransactionsUseCase listTransactionsUseCase,
      CorrectTransactionUseCase correctTransactionUseCase,
      ReverseTransactionUseCase reverseTransactionUseCase) {
    this.registerTransactionUseCase = registerTransactionUseCase;
    this.getTransactionUseCase = getTransactionUseCase;
    this.listTransactionsUseCase = listTransactionsUseCase;
    this.correctTransactionUseCase = correctTransactionUseCase;
    this.reverseTransactionUseCase = reverseTransactionUseCase;
  }

  @PostMapping
  @Operation(
      summary = "Register a deposit with a positive amount or a withdrawal with a negative one")
  @ApiResponse(responseCode = "201", description = "Transaction registered")
  public ResponseEntity<TransactionResponse> register(
      @Valid @RequestBody TransactionRequest request) {
    TransactionResponse response =
        TransactionWebMapper.toResponse(
            registerTransactionUseCase.register(TransactionWebMapper.toRegisterCommand(request)));
    URI location =
        ServletUriComponentsBuilder.fromCurrentRequestUri()
            .path(TRANSACTION_ID_PATH)
            .buildAndExpand(response.transactionId())
            .toUri();
    return ResponseEntity.created(location).body(response);
  }

  @GetMapping
  @Operation(
      summary = "List transactions, optionally filtered by account number",
      description = "Sortable by occurredAt; newest first by default")
  public PagedModel<TransactionResponse> list(
      @RequestParam(required = false) @Nullable String accountNumber,
      @ParameterObject @PageableDefault(size = DEFAULT_PAGE_SIZE) Pageable pageable) {
    Pageable entityPageable =
        PageRequest.of(
            pageable.getPageNumber(),
            pageable.getPageSize(),
            SortableTransactionProperty.toEntitySort(pageable.getSort()));
    return new PagedModel<>(findTransactions(accountNumber, entityPageable));
  }

  @GetMapping(TRANSACTION_ID_PATH)
  public TransactionResponse get(@PathVariable UUID transactionId) {
    return TransactionWebMapper.toResponse(getTransactionUseCase.get(transactionId));
  }

  @PutMapping(TRANSACTION_ID_PATH)
  @Operation(
      summary = "Correct a transaction by reversing it and registering the new amount",
      description = "Returns the new transaction")
  public TransactionResponse correct(
      @PathVariable UUID transactionId, @Valid @RequestBody TransactionCorrectionRequest request) {
    return TransactionWebMapper.toResponse(
        correctTransactionUseCase.correct(
            TransactionWebMapper.toCorrectCommand(transactionId, request)));
  }

  @DeleteMapping(TRANSACTION_ID_PATH)
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @Operation(summary = "Reverse a transaction with a compensating entry")
  public void reverse(@PathVariable UUID transactionId) {
    reverseTransactionUseCase.reverse(transactionId);
  }

  private Page<TransactionResponse> findTransactions(
      @Nullable String accountNumber, Pageable pageable) {
    if (accountNumber == null) {
      return listTransactionsUseCase.list(pageable).map(TransactionWebMapper::toResponse);
    }
    return listTransactionsUseCase
        .listByAccount(accountNumber, pageable)
        .map(TransactionWebMapper::toResponse);
  }
}
