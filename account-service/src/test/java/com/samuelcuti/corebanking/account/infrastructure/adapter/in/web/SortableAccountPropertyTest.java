package com.samuelcuti.corebanking.account.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.data.domain.Sort;
import org.springframework.data.domain.Sort.Order;

class SortableAccountPropertyTest {

  private static final String ACCOUNT_NUMBER = "accountNumber";
  private static final String TYPE = "type";
  private static final String CUSTOMER_ID = "customerId";
  private static final String INTERNAL_ID = "id";
  private static final String UNKNOWN_PROPERTY = "foo";
  private static final String INITIAL_BALANCE = "initialBalance";
  private static final String AVAILABLE_BALANCE = "availableBalance";
  private static final String ACTIVE = "active";
  private static final String COLUMN_NAME = "account_number";
  private static final String UPPERCASE_ACCOUNT_NUMBER = "ACCOUNTNUMBER";
  private static final String SUPPORTED_API_NAMES = "accountNumber, type, customerId";

  @Test
  void unsortedRequestFallsBackToInternalId() {
    Sort apiSort = Sort.unsorted();

    Sort entitySort = SortableAccountProperty.toEntitySort(apiSort);

    assertThat(entitySort).containsExactly(Order.asc(INTERNAL_ID));
  }

  @ParameterizedTest
  @ValueSource(strings = {ACCOUNT_NUMBER, TYPE, CUSTOMER_ID})
  void whitelistedPropertyKeepsDirectionAndInternalIdBreaksTies(String property) {
    Sort apiSort = Sort.by(Order.desc(property));

    Sort entitySort = SortableAccountProperty.toEntitySort(apiSort);

    assertThat(entitySort).containsExactly(Order.desc(property), Order.asc(INTERNAL_ID));
  }

  @Test
  void severalOrdersKeepRequestedSequenceBeforeTiebreaker() {
    Sort apiSort = Sort.by(Order.asc(CUSTOMER_ID), Order.desc(ACCOUNT_NUMBER));

    Sort entitySort = SortableAccountProperty.toEntitySort(apiSort);

    assertThat(entitySort)
        .containsExactly(
            Order.asc(CUSTOMER_ID), Order.desc(ACCOUNT_NUMBER), Order.asc(INTERNAL_ID));
  }

  @Test
  void ignoreCaseIsPreserved() {
    Sort apiSort = Sort.by(Order.asc(TYPE).ignoreCase());

    Sort entitySort = SortableAccountProperty.toEntitySort(apiSort);

    assertThat(entitySort).containsExactly(Order.asc(TYPE).ignoreCase(), Order.asc(INTERNAL_ID));
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        UNKNOWN_PROPERTY,
        INTERNAL_ID,
        INITIAL_BALANCE,
        AVAILABLE_BALANCE,
        ACTIVE,
        COLUMN_NAME,
        UPPERCASE_ACCOUNT_NUMBER
      })
  void propertyOutsideWhitelistIsRejectedWithReceivedNameAndSupportedProperties(String property) {
    Sort apiSort = Sort.by(property);

    UnsupportedSortPropertyException exception =
        catchThrowableOfType(
            UnsupportedSortPropertyException.class,
            () -> SortableAccountProperty.toEntitySort(apiSort));

    assertThat(exception).hasMessageContaining(property);
    assertThat(exception.supportedProperties()).isEqualTo(SUPPORTED_API_NAMES);
  }

  @Test
  void supportedApiNamesListsWhitelistInDeclarationOrder() {
    String supported = SortableAccountProperty.supportedApiNames();

    assertThat(supported).isEqualTo(SUPPORTED_API_NAMES);
  }
}
