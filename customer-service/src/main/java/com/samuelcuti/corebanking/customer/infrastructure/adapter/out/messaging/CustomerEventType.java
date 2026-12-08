package com.samuelcuti.corebanking.customer.infrastructure.adapter.out.messaging;

enum CustomerEventType {
  CUSTOMER_CREATED("CustomerCreated"),
  CUSTOMER_UPDATED("CustomerUpdated"),
  CUSTOMER_DEACTIVATED("CustomerDeactivated");

  private final String wireName;

  CustomerEventType(String wireName) {
    this.wireName = wireName;
  }

  String wireName() {
    return wireName;
  }
}
