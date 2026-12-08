package com.samuelcuti.corebanking.customer.infrastructure.adapter.in.web;

import com.samuelcuti.corebanking.customer.application.port.in.DeactivateCustomerUseCase;
import com.samuelcuti.corebanking.customer.application.port.in.GetCustomerUseCase;
import com.samuelcuti.corebanking.customer.application.port.in.ListCustomersUseCase;
import com.samuelcuti.corebanking.customer.application.port.in.RegisterCustomerUseCase;
import com.samuelcuti.corebanking.customer.application.port.in.ReplaceCustomerUseCase;
import com.samuelcuti.corebanking.customer.application.port.in.UpdateCustomerUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.UUID;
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

@Tag(name = "Customers", description = "Customer registration and maintenance")
@RestController
@RequestMapping(CustomerController.CUSTOMERS_PATH)
final class CustomerController {

  static final String CUSTOMERS_PATH = "/api/clientes";
  private static final String CUSTOMER_ID_PATH = "/{customerId}";
  private static final int DEFAULT_PAGE_SIZE = 20;

  private final RegisterCustomerUseCase registerCustomerUseCase;
  private final GetCustomerUseCase getCustomerUseCase;
  private final ListCustomersUseCase listCustomersUseCase;
  private final ReplaceCustomerUseCase replaceCustomerUseCase;
  private final UpdateCustomerUseCase updateCustomerUseCase;
  private final DeactivateCustomerUseCase deactivateCustomerUseCase;

  CustomerController(
      RegisterCustomerUseCase registerCustomerUseCase,
      GetCustomerUseCase getCustomerUseCase,
      ListCustomersUseCase listCustomersUseCase,
      ReplaceCustomerUseCase replaceCustomerUseCase,
      UpdateCustomerUseCase updateCustomerUseCase,
      DeactivateCustomerUseCase deactivateCustomerUseCase) {
    this.registerCustomerUseCase = registerCustomerUseCase;
    this.getCustomerUseCase = getCustomerUseCase;
    this.listCustomersUseCase = listCustomersUseCase;
    this.replaceCustomerUseCase = replaceCustomerUseCase;
    this.updateCustomerUseCase = updateCustomerUseCase;
    this.deactivateCustomerUseCase = deactivateCustomerUseCase;
  }

  @PostMapping
  @ApiResponse(responseCode = "201", description = "Customer registered")
  public ResponseEntity<CustomerResponse> register(@Valid @RequestBody CustomerRequest request) {
    CustomerResponse response =
        CustomerWebMapper.toResponse(
            registerCustomerUseCase.register(CustomerWebMapper.toRegisterCommand(request)));
    URI location =
        ServletUriComponentsBuilder.fromCurrentRequestUri()
            .path(CUSTOMER_ID_PATH)
            .buildAndExpand(response.customerId())
            .toUri();
    return ResponseEntity.created(location).body(response);
  }

  @GetMapping
  @Operation(summary = "List customers", description = "Sortable by name, identification and age")
  public PagedModel<CustomerResponse> list(
      @ParameterObject @PageableDefault(size = DEFAULT_PAGE_SIZE) Pageable pageable) {
    Pageable entityPageable =
        PageRequest.of(
            pageable.getPageNumber(),
            pageable.getPageSize(),
            SortableCustomerProperty.toEntitySort(pageable.getSort()));
    Page<CustomerResponse> customers =
        listCustomersUseCase.list(entityPageable).map(CustomerWebMapper::toResponse);
    return new PagedModel<>(customers);
  }

  @GetMapping(CUSTOMER_ID_PATH)
  public CustomerResponse get(@PathVariable UUID customerId) {
    return CustomerWebMapper.toResponse(getCustomerUseCase.get(customerId));
  }

  @PutMapping(CUSTOMER_ID_PATH)
  public CustomerResponse replace(
      @PathVariable UUID customerId, @Valid @RequestBody CustomerRequest request) {
    return CustomerWebMapper.toResponse(
        replaceCustomerUseCase.replace(CustomerWebMapper.toReplaceCommand(customerId, request)));
  }

  @PatchMapping(CUSTOMER_ID_PATH)
  @Operation(summary = "Update only the provided customer fields")
  public CustomerResponse update(
      @PathVariable UUID customerId, @Valid @RequestBody CustomerPatchRequest request) {
    return CustomerWebMapper.toResponse(
        updateCustomerUseCase.update(CustomerWebMapper.toUpdateCommand(customerId, request)));
  }

  @DeleteMapping(CUSTOMER_ID_PATH)
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @Operation(summary = "Deactivate a customer")
  public void deactivate(@PathVariable UUID customerId) {
    deactivateCustomerUseCase.deactivate(customerId);
  }
}
