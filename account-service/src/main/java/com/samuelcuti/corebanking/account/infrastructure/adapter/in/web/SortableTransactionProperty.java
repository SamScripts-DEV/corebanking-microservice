package com.samuelcuti.corebanking.account.infrastructure.adapter.in.web;

import java.util.Arrays;
import java.util.stream.Collectors;
import org.springframework.data.domain.Sort;

enum SortableTransactionProperty {
  OCCURRED_AT("occurredAt", "occurredAt");

  private static final String TIEBREAKER_PATH = "id";
  private static final String API_NAME_SEPARATOR = ", ";
  private static final Sort NEWEST_FIRST =
      Sort.by(OCCURRED_AT.entityPath, TIEBREAKER_PATH).descending();

  private final String apiName;
  private final String entityPath;

  SortableTransactionProperty(String apiName, String entityPath) {
    this.apiName = apiName;
    this.entityPath = entityPath;
  }

  static Sort toEntitySort(Sort apiSort) {
    return apiSort.stream()
        .map(SortableTransactionProperty::toEntitySortWithTiebreaker)
        .reduce(Sort::and)
        .orElse(NEWEST_FIRST);
  }

  static String supportedApiNames() {
    return Arrays.stream(values())
        .map(property -> property.apiName)
        .collect(Collectors.joining(API_NAME_SEPARATOR));
  }

  private static Sort toEntitySortWithTiebreaker(Sort.Order apiOrder) {
    Sort entitySort = Sort.by(fromApiName(apiOrder.getProperty()).entityPath, TIEBREAKER_PATH);
    return apiOrder.isAscending() ? entitySort.ascending() : entitySort.descending();
  }

  private static SortableTransactionProperty fromApiName(String apiName) {
    return Arrays.stream(values())
        .filter(property -> property.apiName.equals(apiName))
        .findFirst()
        .orElseThrow(() -> new UnsupportedSortPropertyException(apiName, supportedApiNames()));
  }
}
