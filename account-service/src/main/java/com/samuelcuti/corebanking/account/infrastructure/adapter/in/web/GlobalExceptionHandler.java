package com.samuelcuti.corebanking.account.infrastructure.adapter.in.web;

import com.samuelcuti.corebanking.account.domain.exception.AccountAlreadyExistsException;
import com.samuelcuti.corebanking.account.domain.exception.AccountBusyException;
import com.samuelcuti.corebanking.account.domain.exception.AccountHasBalanceException;
import com.samuelcuti.corebanking.account.domain.exception.AccountInactiveException;
import com.samuelcuti.corebanking.account.domain.exception.AccountNotFoundException;
import com.samuelcuti.corebanking.account.domain.exception.CustomerInactiveException;
import com.samuelcuti.corebanking.account.domain.exception.CustomerNotFoundException;
import com.samuelcuti.corebanking.account.domain.exception.CustomerNotSynchronizedException;
import com.samuelcuti.corebanking.account.domain.exception.DomainException;
import com.samuelcuti.corebanking.account.domain.exception.InitialBalanceLockedException;
import com.samuelcuti.corebanking.account.domain.exception.InsufficientFundsException;
import com.samuelcuti.corebanking.account.domain.exception.InvalidDateRangeException;
import com.samuelcuti.corebanking.account.domain.exception.TransactionAlreadyReversedException;
import com.samuelcuti.corebanking.account.domain.exception.TransactionNotFoundException;
import com.samuelcuti.corebanking.account.domain.exception.TransactionNotReversibleException;
import io.micrometer.tracing.Span;
import io.micrometer.tracing.Tracer;
import java.net.URI;
import java.time.Clock;
import java.util.List;
import java.util.Locale;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

@RestControllerAdvice
final class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

  private static final Logger LOG = LoggerFactory.getLogger(GlobalExceptionHandler.class);

  private static final String ERROR_TYPE_BASE = "https://api.corebanking.local/errors/";
  private static final String CODE = "code";
  private static final String TIMESTAMP = "timestamp";
  private static final String TRACE_ID = "traceId";
  private static final String ERRORS = "errors";
  private static final String VALIDATION_ERROR = "VALIDATION_ERROR";
  private static final String UNSUPPORTED_SORT_PROPERTY = "UNSUPPORTED_SORT_PROPERTY";
  private static final String MALFORMED_REPORT_PERIOD = "MALFORMED_REPORT_PERIOD";
  private static final String INTERNAL_ERROR = "INTERNAL_ERROR";
  private static final String UNEXPECTED_ERROR_LOG = "Unexpected error while handling the request";
  private static final String DOMAIN_REJECTION_LOG =
      "Request rejected by domain rule {} with HTTP status {}";
  private static final String SORT_FIELD = "sort";
  private static final char CODE_SEPARATOR = '_';
  private static final char SLUG_SEPARATOR = '-';

  private final MessageSource messageSource;
  private final Clock clock;
  private final Tracer tracer;

  GlobalExceptionHandler(MessageSource messageSource, Clock clock, Tracer tracer) {
    this.messageSource = messageSource;
    this.clock = clock;
    this.tracer = tracer;
  }

  @ExceptionHandler(InvalidDateRangeException.class)
  ProblemDetail handleBadRequest(DomainException exception) {
    return domainProblem(HttpStatus.BAD_REQUEST, exception);
  }

  @ExceptionHandler({
    AccountNotFoundException.class,
    CustomerNotFoundException.class,
    TransactionNotFoundException.class
  })
  ProblemDetail handleNotFound(DomainException exception) {
    return domainProblem(HttpStatus.NOT_FOUND, exception);
  }

  @ExceptionHandler({
    AccountAlreadyExistsException.class,
    AccountBusyException.class,
    TransactionAlreadyReversedException.class,
    TransactionNotReversibleException.class
  })
  ProblemDetail handleConflict(DomainException exception) {
    return domainProblem(HttpStatus.CONFLICT, exception);
  }

  @ExceptionHandler({
    AccountInactiveException.class,
    AccountHasBalanceException.class,
    CustomerInactiveException.class,
    CustomerNotSynchronizedException.class,
    InitialBalanceLockedException.class,
    InsufficientFundsException.class
  })
  ProblemDetail handleUnprocessable(DomainException exception) {
    return domainProblem(HttpStatus.UNPROCESSABLE_CONTENT, exception);
  }

  @ExceptionHandler(UnsupportedSortPropertyException.class)
  ProblemDetail handleUnsupportedSortProperty(UnsupportedSortPropertyException exception) {
    return invalidParameterProblem(
        SORT_FIELD, message(UNSUPPORTED_SORT_PROPERTY, exception.supportedProperties()));
  }

  @ExceptionHandler(MalformedReportPeriodException.class)
  ProblemDetail handleMalformedReportPeriod() {
    return invalidParameterProblem(ReportPeriodParameter.NAME, message(MALFORMED_REPORT_PERIOD));
  }

  @ExceptionHandler(Exception.class)
  ProblemDetail handleUnexpected(Exception exception) {
    LOG.error(UNEXPECTED_ERROR_LOG, exception);
    ProblemDetail problem = internalErrorProblem(HttpStatus.INTERNAL_SERVER_ERROR);
    complete(problem, INTERNAL_ERROR);
    return problem;
  }

  @Override
  protected @Nullable ResponseEntity<Object> handleExceptionInternal(
      Exception exception,
      @Nullable Object body,
      HttpHeaders headers,
      HttpStatusCode statusCode,
      WebRequest request) {
    if (statusCode.is5xxServerError()) {
      LOG.error(UNEXPECTED_ERROR_LOG, exception);
      return super.handleExceptionInternal(
          exception, internalErrorProblem(statusCode), headers, statusCode, request);
    }
    return super.handleExceptionInternal(exception, body, headers, statusCode, request);
  }

  @Override
  protected ResponseEntity<Object> handleMethodArgumentNotValid(
      MethodArgumentNotValidException exception,
      HttpHeaders headers,
      HttpStatusCode status,
      WebRequest request) {
    List<InvalidField> invalidFields =
        exception.getBindingResult().getFieldErrors().stream().map(this::toInvalidField).toList();
    return handleExceptionInternal(
        exception, validationProblem(invalidFields), headers, status, request);
  }

  @Override
  protected ResponseEntity<Object> createResponseEntity(
      @Nullable Object body, HttpHeaders headers, HttpStatusCode statusCode, WebRequest request) {
    if (body instanceof ProblemDetail problem) {
      complete(problem, codeFor(statusCode));
    }
    return super.createResponseEntity(body, headers, statusCode, request);
  }

  private ProblemDetail domainProblem(HttpStatus status, DomainException exception) {
    LOG.info(DOMAIN_REJECTION_LOG, exception.errorCode(), status.value());
    String detail =
        messageSource.getMessage(
            exception.errorCode(), exception.messageArguments(), LocaleContextHolder.getLocale());
    ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
    complete(problem, exception.errorCode());
    return problem;
  }

  private ProblemDetail internalErrorProblem(HttpStatusCode status) {
    return ProblemDetail.forStatusAndDetail(status, message(INTERNAL_ERROR));
  }

  private ProblemDetail validationProblem(List<InvalidField> invalidFields) {
    ProblemDetail problem =
        ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, message(VALIDATION_ERROR));
    problem.setProperty(ERRORS, invalidFields);
    return problem;
  }

  private ProblemDetail invalidParameterProblem(String parameter, String message) {
    ProblemDetail problem = validationProblem(List.of(new InvalidField(parameter, message)));
    complete(problem, VALIDATION_ERROR);
    return problem;
  }

  private InvalidField toInvalidField(FieldError fieldError) {
    return new InvalidField(
        fieldError.getField(),
        messageSource.getMessage(fieldError, LocaleContextHolder.getLocale()));
  }

  private void complete(ProblemDetail problem, String code) {
    problem.setType(URI.create(ERROR_TYPE_BASE + slugOf(code)));
    problem.setProperty(CODE, code);
    problem.setProperty(TIMESTAMP, clock.instant());
    Span currentSpan = tracer.currentSpan();
    if (currentSpan != null) {
      problem.setProperty(TRACE_ID, currentSpan.context().traceId());
    }
  }

  private String message(String code, Object... arguments) {
    return messageSource.getMessage(code, arguments, LocaleContextHolder.getLocale());
  }

  private static String codeFor(HttpStatusCode status) {
    if (status.isSameCodeAs(HttpStatus.BAD_REQUEST)) {
      return VALIDATION_ERROR;
    }
    if (status.is5xxServerError()) {
      return INTERNAL_ERROR;
    }
    return HttpStatus.valueOf(status.value()).name();
  }

  private static String slugOf(String code) {
    return code.toLowerCase(Locale.ROOT).replace(CODE_SEPARATOR, SLUG_SEPARATOR);
  }

  record InvalidField(String field, String message) {}
}
