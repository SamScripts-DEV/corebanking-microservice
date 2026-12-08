package com.samuelcuti.corebanking.account.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.data.domain.Sort;
import org.springframework.data.domain.Sort.Direction;
import org.springframework.data.domain.Sort.Order;

class SortableTransactionPropertyTest {

  private static final String OCCURRED_AT = "occurredAt";
  private static final String INTERNAL_ID = "id";
  private static final String TRANSACTION_ID = "transactionId";
  private static final String ACCOUNT_NUMBER = "accountNumber";
  private static final String TYPE = "type";
  private static final String AMOUNT = "amount";
  private static final String BALANCE_AFTER = "balanceAfter";
  private static final String STATUS = "status";
  private static final String COLUMN_NAME = "occurred_at";
  private static final String UPPERCASE_OCCURRED_AT = "OCCURREDAT";
  private static final String SUPPORTED_API_NAMES = "occurredAt";

  @Test
  void unsortedRequestFallsBackToNewestFirstWithIdTiebreaker() {
    Sort apiSort = Sort.unsorted();

    Sort entitySort = SortableTransactionProperty.toEntitySort(apiSort);

    assertThat(entitySort).containsExactly(Order.desc(OCCURRED_AT), Order.desc(INTERNAL_ID));
  }

  @ParameterizedTest
  @EnumSource(Direction.class)
  void requestedDirectionAppliesToOccurredAtAndToIdTiebreaker(Direction direction) {
    Sort apiSort = Sort.by(direction, OCCURRED_AT);

    Sort entitySort = SortableTransactionProperty.toEntitySort(apiSort);

    assertThat(entitySort).containsExactlyElementsOf(Sort.by(direction, OCCURRED_AT, INTERNAL_ID));
  }

  @Test
  void ignoreCaseIsDroppedBecauseOccurredAtIsATimestamp() {
    Sort apiSort = Sort.by(Order.asc(OCCURRED_AT).ignoreCase());

    Sort entitySort = SortableTransactionProperty.toEntitySort(apiSort);

    assertThat(entitySort).containsExactly(Order.asc(OCCURRED_AT), Order.asc(INTERNAL_ID));
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        AMOUNT,
        BALANCE_AFTER,
        TYPE,
        STATUS,
        ACCOUNT_NUMBER,
        TRANSACTION_ID,
        INTERNAL_ID,
        COLUMN_NAME,
        UPPERCASE_OCCURRED_AT
      })
  void propertyOutsideWhitelistIsRejectedListingOccurredAt(String property) {
    Sort apiSort = Sort.by(property);

    UnsupportedSortPropertyException exception =
        catchThrowableOfType(
            UnsupportedSortPropertyException.class,
            () -> SortableTransactionProperty.toEntitySort(apiSort));

    assertThat(exception).hasMessageContaining(property);
    assertThat(exception.supportedProperties()).isEqualTo(SUPPORTED_API_NAMES);
  }
}
