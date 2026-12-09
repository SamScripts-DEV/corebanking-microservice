package com.samuelcuti.corebanking.account;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.micrometer.metrics.test.autoconfigure.AutoConfigureMetrics;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.client.RestTestClient;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureRestTestClient
@AutoConfigureMetrics
@Import({
  TestcontainersConfiguration.class,
  CustomerEventsIntegrationTest.CustomerEventsTopicConfiguration.class
})
class AccountMetricsEndToEndTest {

  private static final String ACCOUNTS_PATH = "/api/cuentas";
  private static final String PROMETHEUS_PATH = "/actuator/prometheus";
  private static final String HEALTH_PATH = "/actuator/health";
  private static final String ENVIRONMENT_PATH = "/actuator/env";
  private static final String REQUEST_LATENCY_BUCKET = "http_server_requests_seconds_bucket{";
  private static final String ACCOUNT_SERVICE_TAG = "application=\"account-service\"";
  private static final String ACCOUNTS_URI_TAG = "uri=\"/api/cuentas\"";
  private static final String HALF_SECOND_SLO_BUCKET = "le=\"0.5\"";
  private static final String HIKARI_PENDING_CONNECTIONS = "hikaricp_connections_pending";
  private static final String JVM_MEMORY_USED = "jvm_memory_used_bytes";

  private final RestTestClient client;

  @Autowired
  AccountMetricsEndToEndTest(RestTestClient client) {
    this.client = client;
  }

  @Test
  void prometheusScrapeExposesAccountListingLatencyWithHalfSecondSloBucket() {
    client.get().uri(ACCOUNTS_PATH).exchange().expectStatus().isOk();

    String scrape = scrapePrometheus();

    assertThat(scrape).contains(HIKARI_PENDING_CONNECTIONS, JVM_MEMORY_USED);
    assertThat(scrape.lines())
        .filteredOn(line -> line.startsWith(REQUEST_LATENCY_BUCKET))
        .anySatisfy(bucket ->
            assertThat(bucket)
                .contains(ACCOUNT_SERVICE_TAG, ACCOUNTS_URI_TAG, HALF_SECOND_SLO_BUCKET));
  }

  @Test
  void healthStaysExposedForComposeHealthcheck() {
    client.get().uri(HEALTH_PATH).exchange().expectStatus().isOk();
  }

  @Test
  void environmentEndpointIsNotExposed() {
    client.get().uri(ENVIRONMENT_PATH).exchange().expectStatus().isNotFound();
  }

  private String scrapePrometheus() {
    return client
        .get()
        .uri(PROMETHEUS_PATH)
        .exchange()
        .expectStatus()
        .isOk()
        .expectBody(String.class)
        .returnResult()
        .getResponseBody();
  }
}
