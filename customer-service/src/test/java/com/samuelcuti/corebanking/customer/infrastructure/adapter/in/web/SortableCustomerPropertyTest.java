package com.samuelcuti.corebanking.customer.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.data.domain.Sort;
import org.springframework.data.domain.Sort.Order;

class SortableCustomerPropertyTest {

  private static final String NAME = "name";
  private static final String IDENTIFICATION = "identification";
  private static final String IDENTIFICATION_NUMBER = "identification.number";
  private static final String AGE = "age";
  private static final String INTERNAL_ID = "id";
  private static final String UNKNOWN_PROPERTY = "foo";
  private static final String PASSWORD_HASH = "passwordHash";
  private static final String CUSTOMER_ID = "customerId";
  private static final String UPPERCASE_NAME = "NAME";

  @Test
  void unsortedRequestFallsBackToInternalId() {
    Sort apiSort = Sort.unsorted();

    Sort entitySort = SortableCustomerProperty.toEntitySort(apiSort);

    assertThat(entitySort).containsExactly(Order.asc(INTERNAL_ID));
  }

  @Test
  void nameIsKeptAndInternalIdBreaksTies() {
    Sort apiSort = Sort.by(Order.asc(NAME));

    Sort entitySort = SortableCustomerProperty.toEntitySort(apiSort);

    assertThat(entitySort).containsExactly(Order.asc(NAME), Order.asc(INTERNAL_ID));
  }

  @Test
  void identificationIsTranslatedToEntityPathKeepingDirection() {
    Sort apiSort = Sort.by(Order.desc(IDENTIFICATION));

    Sort entitySort = SortableCustomerProperty.toEntitySort(apiSort);

    assertThat(entitySort)
        .containsExactly(Order.desc(IDENTIFICATION_NUMBER), Order.asc(INTERNAL_ID));
  }

  @Test
  void ageIsKeptAndInternalIdBreaksTies() {
    Sort apiSort = Sort.by(AGE);

    Sort entitySort = SortableCustomerProperty.toEntitySort(apiSort);

    assertThat(entitySort).containsExactly(Order.asc(AGE), Order.asc(INTERNAL_ID));
  }

  @Test
  void severalOrdersKeepRequestedSequenceBeforeTiebreaker() {
    Sort apiSort = Sort.by(Order.desc(AGE), Order.asc(NAME));

    Sort entitySort = SortableCustomerProperty.toEntitySort(apiSort);

    assertThat(entitySort)
        .containsExactly(Order.desc(AGE), Order.asc(NAME), Order.asc(INTERNAL_ID));
  }

  @Test
  void ignoreCaseIsPreserved() {
    Sort apiSort = Sort.by(Order.asc(NAME).ignoreCase());

    Sort entitySort = SortableCustomerProperty.toEntitySort(apiSort);

    assertThat(entitySort).containsExactly(Order.asc(NAME).ignoreCase(), Order.asc(INTERNAL_ID));
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        UNKNOWN_PROPERTY,
        INTERNAL_ID,
        PASSWORD_HASH,
        CUSTOMER_ID,
        IDENTIFICATION_NUMBER,
        UPPERCASE_NAME
      })
  void propertyOutsideWhitelistIsRejectedWithReceivedName(String property) {
    Sort apiSort = Sort.by(property);

    UnsupportedSortPropertyException exception =
        catchThrowableOfType(
            UnsupportedSortPropertyException.class,
            () -> SortableCustomerProperty.toEntitySort(apiSort));

    assertThat(exception.property()).isEqualTo(property);
  }
}
