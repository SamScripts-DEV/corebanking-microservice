package com.samuelcuti.corebanking.account.infrastructure.adapter.in.web;

import com.samuelcuti.corebanking.account.application.port.in.GenerateAccountStatementUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Reports", description = "Account statements of a customer for a date range")
@RestController
@RequestMapping(ReportController.REPORTS_PATH)
final class ReportController {

  static final String REPORTS_PATH = "/api/reportes";
  private static final String CUSTOMER_ID_PARAMETER = "clienteId";

  private final GenerateAccountStatementUseCase generateAccountStatementUseCase;

  ReportController(GenerateAccountStatementUseCase generateAccountStatementUseCase) {
    this.generateAccountStatementUseCase = generateAccountStatementUseCase;
  }

  @GetMapping
  @Operation(
      summary = "Generate the account statement of a customer",
      description =
          "fecha is the period as from,to with ISO-8601 dates, for example 2022-02-01,2022-02-28;"
              + " both days are included and interpreted in America/Guayaquil")
  public AccountStatementResponse generate(
      @RequestParam(CUSTOMER_ID_PARAMETER) UUID customerId,
      @RequestParam(ReportPeriodParameter.NAME) String requestedPeriod) {
    return AccountStatementWebMapper.toResponse(
        generateAccountStatementUseCase.generate(
            customerId, ReportPeriodParameter.toReportPeriod(requestedPeriod)));
  }
}
