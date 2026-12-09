package com.samuelcuti.corebanking.customer;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.DocumentContext;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.client.RestTestClient;

@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = "corebanking.outbox.relay-enabled=false")
@AutoConfigureRestTestClient
@ExtendWith(OutputCaptureExtension.class)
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
  private static final String INFO_LEVEL = "INFO";

  private final RestTestClient client;

  @Autowired
  CustomerApiEndToEndTest(RestTestClient client) {
    this.client = client;
  }

  @Test
  void registeringSameIdentificationTwiceReturnsConflictTraceableInLog(CapturedOutput output) {
    register(JOSE_LEMA_JSON)
        .expectStatus()
        .isCreated()
        .expectHeader()
        .exists(HttpHeaders.LOCATION)
        .expectBody()
        .jsonPath(PASSWORD_PATH)
        .doesNotExist();

    String conflict =
        register(JOSE_LEMA_JSON)
            .expectStatus()
            .isEqualTo(HttpStatus.CONFLICT)
            .expectHeader()
            .contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)
            .expectBody(String.class)
            .returnResult()
            .getResponseBody();
    DocumentContext problem = JsonPath.parse(conflict);
    String traceId = problem.read(TRACE_ID_PATH, String.class);

    assertThat(problem.read(CODE_PATH, String.class)).isEqualTo(IDENTIFICATION_ALREADY_EXISTS);
    assertThat(traceId).isNotBlank();
    assertThat(output.getOut().lines())
        .filteredOn(line -> line.contains(traceId))
        .anySatisfy(line -> assertThat(line).contains(INFO_LEVEL, IDENTIFICATION_ALREADY_EXISTS));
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
