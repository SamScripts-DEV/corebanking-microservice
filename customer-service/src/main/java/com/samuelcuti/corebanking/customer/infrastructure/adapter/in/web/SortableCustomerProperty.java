package com.samuelcuti.corebanking.customer.infrastructure.adapter.in.web;

import java.util.Arrays;
import org.springframework.data.domain.Sort;

enum SortableCustomerProperty {
  NAME("name", "name"),
  IDENTIFICATION("identification", "identification.number"),
  AGE("age", "age");

  private static final Sort TIEBREAKER = Sort.by("id");

  private final String apiName;
  private final String entityPath;

  SortableCustomerProperty(String apiName, String entityPath) {
    this.apiName = apiName;
    this.entityPath = entityPath;
  }

  static Sort toEntitySort(Sort apiSort) {
    return Sort.by(apiSort.stream().map(SortableCustomerProperty::toEntityOrder).toList())
        .and(TIEBREAKER);
  }

  private static Sort.Order toEntityOrder(Sort.Order apiOrder) {
    return apiOrder.withProperty(fromApiName(apiOrder.getProperty()).entityPath);
  }

  private static SortableCustomerProperty fromApiName(String apiName) {
    return Arrays.stream(values())
        .filter(property -> property.apiName.equals(apiName))
        .findFirst()
        .orElseThrow(() -> new UnsupportedSortPropertyException(apiName));
  }
}
