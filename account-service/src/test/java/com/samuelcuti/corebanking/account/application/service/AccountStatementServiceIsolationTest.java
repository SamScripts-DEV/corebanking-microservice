package com.samuelcuti.corebanking.account.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import com.samuelcuti.corebanking.account.PostgresTestcontainersConfiguration;
import com.samuelcuti.corebanking.account.application.port.in.GenerateAccountStatementUseCase;
import com.samuelcuti.corebanking.account.application.port.out.AccountStatementRepository;
import com.samuelcuti.corebanking.account.application.port.out.CustomerSnapshotRepository;
import com.samuelcuti.corebanking.account.domain.model.CustomerRevision;
import com.samuelcuti.corebanking.account.domain.model.CustomerSnapshot;
import com.samuelcuti.corebanking.account.domain.model.ReportPeriod;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=validate")
@Import({PostgresTestcontainersConfiguration.class, AccountStatementService.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class AccountStatementServiceIsolationTest {

  private static final UUID MARIANELA_MONTALVO_ID =
      UUID.fromString("5c2d8e4f-1a3b-4c6d-9e8f-7a1b2c3d4e5f");
  private static final String MARIANELA_MONTALVO_NAME = "Marianela Montalvo";
  private static final UUID CREATED_EVENT_ID =
      UUID.fromString("0b8e4c3a-9d2f-4a61-8e57-1c6f2a9d3b40");
  private static final long CREATED_VERSION = 1L;
  private static final boolean ACTIVE = true;
  private static final Instant SYNCHRONIZED_AT = Instant.parse("2022-02-01T13:00:00Z");
  private static final ReportPeriod DOCUMENT_PERIOD =
      new ReportPeriod(LocalDate.parse("2022-02-01"), LocalDate.parse("2022-02-10"));
  private static final String REPEATABLE_READ = "repeatable read";
  private static final String READ_ONLY = "on";
  private static final int READS_OF_THE_STATEMENT = 2;
  private static final String CURRENT_TRANSACTION_SQL =
      "SELECT current_setting('transaction_isolation') AS isolation,"
          + " current_setting('transaction_read_only') AS read_only,"
          + " CAST(now() AS text) AS started_at";

  @MockitoBean private CustomerSnapshotRepository customerSnapshotRepository;
  @MockitoBean private AccountStatementRepository accountStatementRepository;

  private final GenerateAccountStatementUseCase generateAccountStatement;
  private final JdbcClient jdbcClient;

  @Autowired
  AccountStatementServiceIsolationTest(
      GenerateAccountStatementUseCase generateAccountStatement, DataSource dataSource) {
    this.generateAccountStatement = generateAccountStatement;
    this.jdbcClient = JdbcClient.create(dataSource);
  }

  @Test
  void bothReadsOfTheStatementShareOneReadOnlyRepeatableReadPostgresTransaction() {
    List<TransactionInProgress> observed = new ArrayList<>();
    when(customerSnapshotRepository.findById(MARIANELA_MONTALVO_ID))
        .thenAnswer(invocation -> {
          observed.add(currentTransaction());
          return Optional.of(activeMarianelaMontalvo());
        });
    when(accountStatementRepository.findAccountsOf(MARIANELA_MONTALVO_ID, DOCUMENT_PERIOD))
        .thenAnswer(invocation -> {
          observed.add(currentTransaction());
          return List.of();
        });

    generateAccountStatement.generate(MARIANELA_MONTALVO_ID, DOCUMENT_PERIOD);

    assertThat(observed)
        .hasSize(READS_OF_THE_STATEMENT)
        .allSatisfy(transaction -> {
          assertThat(transaction.isolation()).isEqualTo(REPEATABLE_READ);
          assertThat(transaction.readOnly()).isEqualTo(READ_ONLY);
        })
        .extracting(TransactionInProgress::startedAt)
        .containsOnly(observed.getFirst().startedAt());
  }

  private TransactionInProgress currentTransaction() {
    return jdbcClient.sql(CURRENT_TRANSACTION_SQL).query(TransactionInProgress.class).single();
  }

  private static CustomerSnapshot activeMarianelaMontalvo() {
    return CustomerSnapshot.capture(
        new CustomerRevision(
            MARIANELA_MONTALVO_ID,
            CREATED_VERSION,
            MARIANELA_MONTALVO_NAME,
            ACTIVE,
            CREATED_EVENT_ID),
        SYNCHRONIZED_AT);
  }

  record TransactionInProgress(String isolation, String readOnly, String startedAt) {}
}
