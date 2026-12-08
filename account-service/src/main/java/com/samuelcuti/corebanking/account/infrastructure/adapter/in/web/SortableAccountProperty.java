package com.samuelcuti.corebanking.account.infrastructure.adapter.in.web;

import java.util.Arrays;
import java.util.stream.Collectors;
import org.springframework.data.domain.Sort;

enum SortableAccountProperty {
  ACCOUNT_NUMBER("accountNumber", "accountNumber"),
  TYPE("type", "type"),
  CUSTOMER_ID("customerId", "customerId");

  private static final Sort TIEBREAKER = Sort.by("id");
  private static final String API_NAME_SEPARATOR = ", ";

  private final String apiName;
  private final String entityPath;

  SortableAccountProperty(String apiName, String entityPath) {
    this.apiName = apiName;
    this.entityPath = entityPath;
  }

  static Sort toEntitySort(Sort apiSort) {
    return Sort.by(apiSort.stream().map(SortableAccountProperty::toEntityOrder).toList())
        .and(TIEBREAKER);
  }

  static String supportedApiNames() {
    return Arrays.stream(values())
        .map(property -> property.apiName)
        .collect(Collectors.joining(API_NAME_SEPARATOR));
  }

  private static Sort.Order toEntityOrder(Sort.Order apiOrder) {
    return apiOrder.withProperty(fromApiName(apiOrder.getProperty()).entityPath);
  }

  private static SortableAccountProperty fromApiName(String apiName) {
    return Arrays.stream(values())
        .filter(property -> property.apiName.equals(apiName))
        .findFirst()
        .orElseThrow(() -> new UnsupportedSortPropertyException(apiName, supportedApiNames()));
  }
}
