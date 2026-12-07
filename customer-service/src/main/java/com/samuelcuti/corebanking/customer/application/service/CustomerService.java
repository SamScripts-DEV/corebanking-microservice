package com.samuelcuti.corebanking.customer.application.service;

import com.samuelcuti.corebanking.customer.application.port.in.DeactivateCustomerUseCase;
import com.samuelcuti.corebanking.customer.application.port.in.GetCustomerUseCase;
import com.samuelcuti.corebanking.customer.application.port.in.ListCustomersUseCase;
import com.samuelcuti.corebanking.customer.application.port.in.RegisterCustomerCommand;
import com.samuelcuti.corebanking.customer.application.port.in.RegisterCustomerUseCase;
import com.samuelcuti.corebanking.customer.application.port.in.ReplaceCustomerCommand;
import com.samuelcuti.corebanking.customer.application.port.in.ReplaceCustomerUseCase;
import com.samuelcuti.corebanking.customer.application.port.in.UpdateCustomerCommand;
import com.samuelcuti.corebanking.customer.application.port.in.UpdateCustomerUseCase;
import com.samuelcuti.corebanking.customer.application.port.out.CustomerRepository;
import com.samuelcuti.corebanking.customer.application.port.out.PasswordHasher;
import com.samuelcuti.corebanking.customer.domain.exception.CustomerNotFoundException;
import com.samuelcuti.corebanking.customer.domain.exception.IdentificationAlreadyExistsException;
import com.samuelcuti.corebanking.customer.domain.model.Customer;
import com.samuelcuti.corebanking.customer.domain.model.Gender;
import com.samuelcuti.corebanking.customer.domain.model.Identification;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Stream;
import org.springframework.context.annotation.ProxyType;
import org.springframework.context.annotation.Proxyable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Proxyable(ProxyType.INTERFACES)
@Transactional
final class CustomerService
    implements RegisterCustomerUseCase,
        GetCustomerUseCase,
        ListCustomersUseCase,
        ReplaceCustomerUseCase,
        UpdateCustomerUseCase,
        DeactivateCustomerUseCase {

  private final CustomerRepository customerRepository;
  private final PasswordHasher passwordHasher;

  CustomerService(CustomerRepository customerRepository, PasswordHasher passwordHasher) {
    this.customerRepository = customerRepository;
    this.passwordHasher = passwordHasher;
  }

  @Override
  public Customer register(RegisterCustomerCommand command) {
    Identification identification = new Identification(command.identification());
    ensureIdentificationAvailable(identification);
    Customer customer =
        Customer.register(
            command.name(),
            command.gender(),
            command.age(),
            identification,
            command.address(),
            command.phone(),
            passwordHasher.hash(command.password()));
    return customerRepository.save(customer);
  }

  @Override
  @Transactional(readOnly = true)
  public Customer get(UUID customerId) {
    return findExisting(customerId);
  }

  @Override
  @Transactional(readOnly = true)
  public Page<Customer> list(Pageable pageable) {
    return customerRepository.findAll(pageable);
  }

  @Override
  public Customer replace(ReplaceCustomerCommand command) {
    Customer customer = findExisting(command.customerId());
    changeProfile(
        customer,
        command.name(),
        command.gender(),
        command.age(),
        command.identification(),
        command.address(),
        command.phone());
    changePassword(customer, command.password());
    return customerRepository.save(customer);
  }

  @Override
  public Customer update(UpdateCustomerCommand command) {
    Customer customer = findExisting(command.customerId());
    boolean profileChangeRequested = requestsProfileChange(command);
    boolean passwordChangeRequested = command.password() != null;
    if (!profileChangeRequested && !passwordChangeRequested) {
      return customer;
    }
    if (profileChangeRequested) {
      mergeProfile(customer, command);
    }
    if (passwordChangeRequested) {
      changePassword(customer, command.password());
    }
    return customerRepository.save(customer);
  }

  @Override
  public void deactivate(UUID customerId) {
    Customer customer = findExisting(customerId);
    customer.deactivate();
    customerRepository.save(customer);
  }

  private Customer findExisting(UUID customerId) {
    return customerRepository
        .findByCustomerId(customerId)
        .orElseThrow(() -> new CustomerNotFoundException(customerId));
  }

  private void mergeProfile(Customer customer, UpdateCustomerCommand command) {
    changeProfile(
        customer,
        Objects.requireNonNullElse(command.name(), customer.name()),
        Objects.requireNonNullElse(command.gender(), customer.gender()),
        Objects.requireNonNullElse(command.age(), customer.age()),
        Objects.requireNonNullElse(command.identification(), customer.identification().number()),
        Objects.requireNonNullElse(command.address(), customer.address()),
        Objects.requireNonNullElse(command.phone(), customer.phone()));
  }

  private void changeProfile(
      Customer customer,
      String name,
      Gender gender,
      int age,
      String identificationNumber,
      String address,
      String phone) {
    Identification identification = new Identification(identificationNumber);
    ensureIdentificationAvailableIfChanged(customer, identification);
    customer.updateProfile(name, gender, age, identification, address, phone);
  }

  private void changePassword(Customer customer, String rawPassword) {
    customer.changePassword(passwordHasher.hash(rawPassword));
  }

  private void ensureIdentificationAvailableIfChanged(
      Customer customer, Identification identification) {
    if (!identification.equals(customer.identification())) {
      ensureIdentificationAvailable(identification);
    }
  }

  private void ensureIdentificationAvailable(Identification identification) {
    if (customerRepository.existsByIdentification(identification)) {
      throw new IdentificationAlreadyExistsException(identification);
    }
  }

  private static boolean requestsProfileChange(UpdateCustomerCommand command) {
    return Stream.of(
            command.name(),
            command.gender(),
            command.age(),
            command.identification(),
            command.address(),
            command.phone())
        .anyMatch(Objects::nonNull);
  }
}
