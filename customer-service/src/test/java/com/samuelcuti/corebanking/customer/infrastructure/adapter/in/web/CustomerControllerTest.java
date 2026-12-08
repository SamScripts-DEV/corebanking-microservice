package com.samuelcuti.corebanking.customer.infrastructure.adapter.in.web;

import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.JOSE_LEMA_ADDRESS;
import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.JOSE_LEMA_AGE;
import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.JOSE_LEMA_GENDER;
import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.JOSE_LEMA_IDENTIFICATION;
import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.JOSE_LEMA_NAME;
import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.JOSE_LEMA_PHONE;
import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.MARIANELA_MONTALVO_IDENTIFICATION;
import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.MARIANELA_MONTALVO_NAME;
import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.aCustomer;
import static com.samuelcuti.corebanking.customer.domain.model.CustomerTestBuilder.aMarianelaMontalvo;
import static com.samuelcuti.corebanking.customer.infrastructure.adapter.in.web.CustomerRequestTestBuilder.JOSE_LEMA_PASSWORD;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.samuelcuti.corebanking.customer.application.port.in.DeactivateCustomerUseCase;
import com.samuelcuti.corebanking.customer.application.port.in.GetCustomerUseCase;
import com.samuelcuti.corebanking.customer.application.port.in.ListCustomersUseCase;
import com.samuelcuti.corebanking.customer.application.port.in.RegisterCustomerCommand;
import com.samuelcuti.corebanking.customer.application.port.in.RegisterCustomerUseCase;
import com.samuelcuti.corebanking.customer.application.port.in.ReplaceCustomerCommand;
import com.samuelcuti.corebanking.customer.application.port.in.ReplaceCustomerUseCase;
import com.samuelcuti.corebanking.customer.application.port.in.UpdateCustomerCommand;
import com.samuelcuti.corebanking.customer.application.port.in.UpdateCustomerUseCase;
import com.samuelcuti.corebanking.customer.domain.model.Customer;
import io.micrometer.tracing.Tracer;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.domain.Sort.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

@WebMvcTest(CustomerController.class)
class CustomerControllerTest {

  private static final String CUSTOMERS_PATH = "/api/clientes";
  private static final String CUSTOMER_PATH = "/api/clientes/{customerId}";
  private static final String PATH_SEPARATOR = "/";
  private static final UUID JOSE_LEMA_CUSTOMER_ID =
      UUID.fromString("8d3f6b2a-5c7e-4f19-a0b4-6e2d9c7f1a35");
  private static final String MALFORMED_CUSTOMER_ID = "478758";
  private static final String RELOCATED_ADDRESS = "13 junio y Equinoccial";

  private static final String SORT_PARAMETER = "sort";
  private static final String SIZE_PARAMETER = "size";
  private static final String NAME_DESCENDING = "name,desc";
  private static final String OVERSIZED_PAGE_SIZE = "500";
  private static final int FIRST_PAGE = 0;
  private static final int DEFAULT_PAGE_SIZE = 20;
  private static final int MAX_PAGE_SIZE = 100;
  private static final int STORED_CUSTOMERS = 2;
  private static final int SINGLE_PAGE = 1;
  private static final String INTERNAL_ID = "id";
  private static final Pageable FIRST_PAGE_BY_ID =
      PageRequest.of(FIRST_PAGE, DEFAULT_PAGE_SIZE, Sort.by(INTERNAL_ID));

  private static final String ROOT_PATH = "$";
  private static final String PASSWORD_PATH = "$.password";
  private static final String CONTENT_CUSTOMER_IDS_PATH = "$.content[*].customerId";
  private static final String CONTENT_PASSWORDS_PATH = "$.content[*].password";
  private static final String PAGE_PATH = "$.page";
  private static final String CUSTOMER_ID = "customerId";
  private static final String NAME = "name";
  private static final String IDENTIFICATION = "identification";
  private static final String ACTIVE = "active";
  private static final String SIZE = "size";
  private static final String NUMBER = "number";
  private static final String TOTAL_ELEMENTS = "totalElements";
  private static final String TOTAL_PAGES = "totalPages";

  private static final String JOSE_LEMA_REQUEST_JSON =
      """
      {
        "name": "Jose Lema",
        "gender": "MALE",
        "age": 35,
        "identification": "1002456786",
        "address": "Otavalo sn y principal",
        "phone": "098254785",
        "password": "1234"
      }
      """;
  private static final String REQUEST_WITHOUT_NAME_JSON =
      """
      {
        "gender": "MALE",
        "age": 35,
        "identification": "1002456786",
        "address": "Otavalo sn y principal",
        "phone": "098254785",
        "password": "1234"
      }
      """;
  private static final String REQUEST_WITH_NINE_DIGIT_IDENTIFICATION_JSON =
      """
      {
        "name": "Jose Lema",
        "gender": "MALE",
        "age": 35,
        "identification": "100245678",
        "address": "Otavalo sn y principal",
        "phone": "098254785",
        "password": "1234"
      }
      """;
  private static final String RELOCATION_PATCH_JSON =
      """
      {"address": "13 junio y Equinoccial"}
      """;
  private static final String EMPTY_PATCH_JSON = "{}";
  private static final String THREE_CHARACTER_PASSWORD_PATCH_JSON =
      """
      {"password": "123"}
      """;

  private final MockMvcTester mvc;

  @MockitoBean private RegisterCustomerUseCase registerCustomerUseCase;
  @MockitoBean private GetCustomerUseCase getCustomerUseCase;
  @MockitoBean private ListCustomersUseCase listCustomersUseCase;
  @MockitoBean private ReplaceCustomerUseCase replaceCustomerUseCase;
  @MockitoBean private UpdateCustomerUseCase updateCustomerUseCase;
  @MockitoBean private DeactivateCustomerUseCase deactivateCustomerUseCase;
  @MockitoBean private Clock clock;
  @MockitoBean private Tracer tracer;

  @Autowired
  CustomerControllerTest(MockMvcTester mvc) {
    this.mvc = mvc;
  }

  @Test
  void registerRespondsCreatedWithLocationAndWithoutPassword() {
    Customer joseLema = aCustomer().build();
    when(registerCustomerUseCase.register(any())).thenReturn(joseLema);

    MvcTestResult result =
        mvc.post()
            .uri(CUSTOMERS_PATH)
            .contentType(MediaType.APPLICATION_JSON)
            .content(JOSE_LEMA_REQUEST_JSON)
            .exchange();

    assertThat(result).hasStatus(HttpStatus.CREATED);
    assertThat(result.getResponse().getHeader(HttpHeaders.LOCATION))
        .endsWith(CUSTOMERS_PATH + PATH_SEPARATOR + joseLema.customerId());
    assertThat(result)
        .bodyJson()
        .doesNotHavePath(PASSWORD_PATH)
        .extractingPath(ROOT_PATH)
        .asMap()
        .containsEntry(CUSTOMER_ID, joseLema.customerId().toString())
        .containsEntry(NAME, JOSE_LEMA_NAME)
        .containsEntry(IDENTIFICATION, JOSE_LEMA_IDENTIFICATION)
        .containsEntry(ACTIVE, true);
  }

  @Test
  void registerSendsEveryRequestFieldToUseCase() {
    when(registerCustomerUseCase.register(any())).thenReturn(aCustomer().build());

    MvcTestResult result =
        mvc.post()
            .uri(CUSTOMERS_PATH)
            .contentType(MediaType.APPLICATION_JSON)
            .content(JOSE_LEMA_REQUEST_JSON)
            .exchange();

    assertThat(result).hasStatus(HttpStatus.CREATED);
    verify(registerCustomerUseCase)
        .register(
            new RegisterCustomerCommand(
                JOSE_LEMA_NAME,
                JOSE_LEMA_GENDER,
                JOSE_LEMA_AGE,
                JOSE_LEMA_IDENTIFICATION,
                JOSE_LEMA_ADDRESS,
                JOSE_LEMA_PHONE,
                JOSE_LEMA_PASSWORD));
  }

  @ParameterizedTest
  @MethodSource("malformedRegistrations")
  void registerRejectsMalformedRequestWithoutCallingUseCase(String malformedRequest) {
    MvcTestResult result =
        mvc.post()
            .uri(CUSTOMERS_PATH)
            .contentType(MediaType.APPLICATION_JSON)
            .content(malformedRequest)
            .exchange();

    assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
    verifyNoInteractions(registerCustomerUseCase);
  }

  @Test
  void listWithoutParametersRequestsFirstPageOfTwentySortedById() {
    givenStoredCustomers(aCustomer().build());

    MvcTestResult result = mvc.get().uri(CUSTOMERS_PATH).exchange();

    assertThat(result).hasStatusOk();
    verify(listCustomersUseCase).list(FIRST_PAGE_BY_ID);
  }

  @Test
  void listRespondsWithContentAndPageMetadataWithoutPasswords() {
    Customer joseLema = aCustomer().build();
    Customer marianelaMontalvo = aMarianelaMontalvo().build();
    givenStoredCustomers(joseLema, marianelaMontalvo);

    MvcTestResult result = mvc.get().uri(CUSTOMERS_PATH).exchange();

    assertThat(result).hasStatusOk();
    assertThat(result)
        .bodyJson()
        .extractingPath(CONTENT_CUSTOMER_IDS_PATH)
        .asArray()
        .containsExactly(
            joseLema.customerId().toString(), marianelaMontalvo.customerId().toString());
    assertThat(result).bodyJson().extractingPath(CONTENT_PASSWORDS_PATH).asArray().isEmpty();
    assertThat(result)
        .bodyJson()
        .extractingPath(PAGE_PATH)
        .asMap()
        .containsExactlyInAnyOrderEntriesOf(
            Map.of(
                SIZE, DEFAULT_PAGE_SIZE,
                NUMBER, FIRST_PAGE,
                TOTAL_ELEMENTS, STORED_CUSTOMERS,
                TOTAL_PAGES, SINGLE_PAGE));
  }

  @Test
  void listTranslatesRequestedSortAndAddsIdTiebreaker() {
    givenStoredCustomers();

    MvcTestResult result =
        mvc.get().uri(CUSTOMERS_PATH).param(SORT_PARAMETER, NAME_DESCENDING).exchange();

    assertThat(result).hasStatusOk();
    verify(listCustomersUseCase)
        .list(
            PageRequest.of(
                FIRST_PAGE, DEFAULT_PAGE_SIZE, Sort.by(Order.desc(NAME), Order.asc(INTERNAL_ID))));
  }

  @Test
  void listCapsOversizedPageAtMaximum() {
    givenStoredCustomers();

    MvcTestResult result =
        mvc.get().uri(CUSTOMERS_PATH).param(SIZE_PARAMETER, OVERSIZED_PAGE_SIZE).exchange();

    assertThat(result).hasStatusOk();
    verify(listCustomersUseCase)
        .list(PageRequest.of(FIRST_PAGE, MAX_PAGE_SIZE, Sort.by(INTERNAL_ID)));
  }

  @Test
  void getRespondsWithCustomer() {
    Customer marianelaMontalvo = aMarianelaMontalvo().build();
    when(getCustomerUseCase.get(marianelaMontalvo.customerId())).thenReturn(marianelaMontalvo);

    MvcTestResult result = mvc.get().uri(CUSTOMER_PATH, marianelaMontalvo.customerId()).exchange();

    assertThat(result).hasStatusOk();
    assertThat(result)
        .bodyJson()
        .doesNotHavePath(PASSWORD_PATH)
        .extractingPath(ROOT_PATH)
        .asMap()
        .containsEntry(CUSTOMER_ID, marianelaMontalvo.customerId().toString())
        .containsEntry(NAME, MARIANELA_MONTALVO_NAME)
        .containsEntry(IDENTIFICATION, MARIANELA_MONTALVO_IDENTIFICATION);
  }

  @Test
  void getRejectsMalformedCustomerId() {
    MvcTestResult result = mvc.get().uri(CUSTOMER_PATH, MALFORMED_CUSTOMER_ID).exchange();

    assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
    verifyNoInteractions(getCustomerUseCase);
  }

  @Test
  void replaceTakesCustomerIdFromPath() {
    Customer joseLema = aCustomer().build();
    when(replaceCustomerUseCase.replace(any())).thenReturn(joseLema);

    MvcTestResult result =
        mvc.put()
            .uri(CUSTOMER_PATH, joseLema.customerId())
            .contentType(MediaType.APPLICATION_JSON)
            .content(JOSE_LEMA_REQUEST_JSON)
            .exchange();

    assertThat(result).hasStatusOk();
    verify(replaceCustomerUseCase)
        .replace(
            new ReplaceCustomerCommand(
                joseLema.customerId(),
                JOSE_LEMA_NAME,
                JOSE_LEMA_GENDER,
                JOSE_LEMA_AGE,
                JOSE_LEMA_IDENTIFICATION,
                JOSE_LEMA_ADDRESS,
                JOSE_LEMA_PHONE,
                JOSE_LEMA_PASSWORD));
  }

  @Test
  void updateSendsOnlyProvidedField() {
    Customer joseLema = aCustomer().build();
    when(updateCustomerUseCase.update(any())).thenReturn(joseLema);

    MvcTestResult result =
        mvc.patch()
            .uri(CUSTOMER_PATH, joseLema.customerId())
            .contentType(MediaType.APPLICATION_JSON)
            .content(RELOCATION_PATCH_JSON)
            .exchange();

    assertThat(result).hasStatusOk();
    verify(updateCustomerUseCase)
        .update(
            new UpdateCustomerCommand(
                joseLema.customerId(), null, null, null, null, RELOCATED_ADDRESS, null, null));
  }

  @Test
  void updateWithEmptyBodyRespondsOkWithAllFieldsAbsent() {
    Customer joseLema = aCustomer().build();
    when(updateCustomerUseCase.update(any())).thenReturn(joseLema);

    MvcTestResult result =
        mvc.patch()
            .uri(CUSTOMER_PATH, joseLema.customerId())
            .contentType(MediaType.APPLICATION_JSON)
            .content(EMPTY_PATCH_JSON)
            .exchange();

    assertThat(result).hasStatusOk();
    verify(updateCustomerUseCase)
        .update(
            new UpdateCustomerCommand(
                joseLema.customerId(), null, null, null, null, null, null, null));
  }

  @Test
  void updateRejectsTooShortPassword() {
    MvcTestResult result =
        mvc.patch()
            .uri(CUSTOMER_PATH, JOSE_LEMA_CUSTOMER_ID)
            .contentType(MediaType.APPLICATION_JSON)
            .content(THREE_CHARACTER_PASSWORD_PATCH_JSON)
            .exchange();

    assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
    verifyNoInteractions(updateCustomerUseCase);
  }

  @Test
  void deactivateRespondsNoContent() {
    MvcTestResult result = mvc.delete().uri(CUSTOMER_PATH, JOSE_LEMA_CUSTOMER_ID).exchange();

    assertThat(result).hasStatus(HttpStatus.NO_CONTENT);
    verify(deactivateCustomerUseCase).deactivate(JOSE_LEMA_CUSTOMER_ID);
  }

  private static Stream<String> malformedRegistrations() {
    return Stream.of(REQUEST_WITHOUT_NAME_JSON, REQUEST_WITH_NINE_DIGIT_IDENTIFICATION_JSON);
  }

  private void givenStoredCustomers(Customer... storedCustomers) {
    when(listCustomersUseCase.list(any()))
        .thenReturn(
            new PageImpl<>(List.of(storedCustomers), FIRST_PAGE_BY_ID, storedCustomers.length));
  }
}
