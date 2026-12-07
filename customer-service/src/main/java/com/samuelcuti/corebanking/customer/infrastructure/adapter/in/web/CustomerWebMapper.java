package com.samuelcuti.corebanking.customer.infrastructure.adapter.in.web;

import com.samuelcuti.corebanking.customer.application.port.in.RegisterCustomerCommand;
import com.samuelcuti.corebanking.customer.application.port.in.ReplaceCustomerCommand;
import com.samuelcuti.corebanking.customer.application.port.in.UpdateCustomerCommand;
import com.samuelcuti.corebanking.customer.domain.model.Customer;
import java.util.UUID;

final class CustomerWebMapper {

  private CustomerWebMapper() {}

  static RegisterCustomerCommand toRegisterCommand(CustomerRequest request) {
    return new RegisterCustomerCommand(
        request.name(),
        request.gender(),
        request.age(),
        request.identification(),
        request.address(),
        request.phone(),
        request.password());
  }

  static ReplaceCustomerCommand toReplaceCommand(UUID customerId, CustomerRequest request) {
    return new ReplaceCustomerCommand(
        customerId,
        request.name(),
        request.gender(),
        request.age(),
        request.identification(),
        request.address(),
        request.phone(),
        request.password());
  }

  static UpdateCustomerCommand toUpdateCommand(UUID customerId, CustomerPatchRequest request) {
    return new UpdateCustomerCommand(
        customerId,
        request.name(),
        request.gender(),
        request.age(),
        request.identification(),
        request.address(),
        request.phone(),
        request.password());
  }

  static CustomerResponse toResponse(Customer customer) {
    return new CustomerResponse(
        customer.customerId(),
        customer.name(),
        customer.gender(),
        customer.age(),
        customer.identification().number(),
        customer.address(),
        customer.phone(),
        customer.active());
  }
}
