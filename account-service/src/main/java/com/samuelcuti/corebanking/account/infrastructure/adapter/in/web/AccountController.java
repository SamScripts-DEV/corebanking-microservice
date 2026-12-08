package com.samuelcuti.corebanking.account.infrastructure.adapter.in.web;

import com.samuelcuti.corebanking.account.application.port.in.DeactivateAccountUseCase;
import com.samuelcuti.corebanking.account.application.port.in.GetAccountUseCase;
import com.samuelcuti.corebanking.account.application.port.in.ListAccountsUseCase;
import com.samuelcuti.corebanking.account.application.port.in.OpenAccountUseCase;
import com.samuelcuti.corebanking.account.application.port.in.ReplaceAccountUseCase;
import com.samuelcuti.corebanking.account.application.port.in.UpdateAccountUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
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
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@Tag(name = "Accounts", description = "Account opening and maintenance")
@RestController
@RequestMapping(AccountController.ACCOUNTS_PATH)
final class AccountController {

  static final String ACCOUNTS_PATH = "/api/cuentas";
  private static final String ACCOUNT_NUMBER_PATH = "/{accountNumber}";
  private static final int DEFAULT_PAGE_SIZE = 20;

  private final OpenAccountUseCase openAccountUseCase;
  private final GetAccountUseCase getAccountUseCase;
  private final ListAccountsUseCase listAccountsUseCase;
  private final ReplaceAccountUseCase replaceAccountUseCase;
  private final UpdateAccountUseCase updateAccountUseCase;
  private final DeactivateAccountUseCase deactivateAccountUseCase;

  AccountController(
      OpenAccountUseCase openAccountUseCase,
      GetAccountUseCase getAccountUseCase,
      ListAccountsUseCase listAccountsUseCase,
      ReplaceAccountUseCase replaceAccountUseCase,
      UpdateAccountUseCase updateAccountUseCase,
      DeactivateAccountUseCase deactivateAccountUseCase) {
    this.openAccountUseCase = openAccountUseCase;
    this.getAccountUseCase = getAccountUseCase;
    this.listAccountsUseCase = listAccountsUseCase;
    this.replaceAccountUseCase = replaceAccountUseCase;
    this.updateAccountUseCase = updateAccountUseCase;
    this.deactivateAccountUseCase = deactivateAccountUseCase;
  }

  @PostMapping
  @ApiResponse(responseCode = "201", description = "Account opened")
  public ResponseEntity<AccountResponse> open(@Valid @RequestBody AccountRequest request) {
    AccountResponse response =
        AccountWebMapper.toResponse(
            openAccountUseCase.open(AccountWebMapper.toOpenCommand(request)));
    URI location =
        ServletUriComponentsBuilder.fromCurrentRequestUri()
            .path(ACCOUNT_NUMBER_PATH)
            .buildAndExpand(response.accountNumber())
            .toUri();
    return ResponseEntity.created(location).body(response);
  }

  @GetMapping
  @Operation(
      summary = "List accounts",
      description = "Sortable by accountNumber, type and customerId")
  public PagedModel<AccountResponse> list(
      @ParameterObject @PageableDefault(size = DEFAULT_PAGE_SIZE) Pageable pageable) {
    Pageable entityPageable =
        PageRequest.of(
            pageable.getPageNumber(),
            pageable.getPageSize(),
            SortableAccountProperty.toEntitySort(pageable.getSort()));
    Page<AccountResponse> accounts =
        listAccountsUseCase.list(entityPageable).map(AccountWebMapper::toResponse);
    return new PagedModel<>(accounts);
  }

  @GetMapping(ACCOUNT_NUMBER_PATH)
  public AccountResponse get(@PathVariable String accountNumber) {
    return AccountWebMapper.toResponse(getAccountUseCase.get(accountNumber));
  }

  @PutMapping(ACCOUNT_NUMBER_PATH)
  @Operation(summary = "Replace the type and initial balance of an account")
  public AccountResponse replace(
      @PathVariable String accountNumber, @Valid @RequestBody AccountReplaceRequest request) {
    return AccountWebMapper.toResponse(
        replaceAccountUseCase.replace(AccountWebMapper.toReplaceCommand(accountNumber, request)));
  }

  @PatchMapping(ACCOUNT_NUMBER_PATH)
  @Operation(summary = "Update only the provided account fields")
  public AccountResponse update(
      @PathVariable String accountNumber, @Valid @RequestBody AccountPatchRequest request) {
    return AccountWebMapper.toResponse(
        updateAccountUseCase.update(AccountWebMapper.toUpdateCommand(accountNumber, request)));
  }

  @DeleteMapping(ACCOUNT_NUMBER_PATH)
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @Operation(summary = "Deactivate an account with zero balance")
  public void deactivate(@PathVariable String accountNumber) {
    deactivateAccountUseCase.deactivate(accountNumber);
  }
}
