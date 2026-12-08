package com.samuelcuti.corebanking.customer;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.client.RestTestClient;

@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = "corebanking.outbox.relay-enabled=false")
@AutoConfigureRestTestClient
@Import(PostgresTestcontainersConfiguration.class)
class CustomerApiEndToEndTest {

  private static final String CUSTOMERS_PATH = "/api/clientes";
  private static final String JOSE_LEMA_JSON =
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
  private static final String PASSWORD_PATH = "$.password";
  private static final String CODE_PATH = "$.code";
  private static final String TRACE_ID_PATH = "$.traceId";
  private static final String IDENTIFICATION_ALREADY_EXISTS = "IDENTIFICATION_ALREADY_EXISTS";

  private final RestTestClient client;

  @Autowired
  CustomerApiEndToEndTest(RestTestClient client) {
    this.client = client;
  }

  @Test
  void registeringSameIdentificationTwiceReturnsTraceableConflict() {
    register(JOSE_LEMA_JSON)
        .expectStatus()
        .isCreated()
        .expectHeader()
        .exists(HttpHeaders.LOCATION)
        .expectBody()
        .jsonPath(PASSWORD_PATH)
        .doesNotExist();

    register(JOSE_LEMA_JSON)
        .expectStatus()
        .isEqualTo(HttpStatus.CONFLICT)
        .expectHeader()
        .contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)
        .expectBody()
        .jsonPath(CODE_PATH)
        .isEqualTo(IDENTIFICATION_ALREADY_EXISTS)
        .jsonPath(TRACE_ID_PATH)
        .isNotEmpty();
  }

  private RestTestClient.ResponseSpec register(String customerJson) {
    return client
        .post()
        .uri(CUSTOMERS_PATH)
        .contentType(MediaType.APPLICATION_JSON)
        .body(customerJson)
        .exchange();
  }
}
