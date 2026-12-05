package com.samuelcuti.corebanking.customer.domain.model;

public final class CustomerTestBuilder {

  public static final String JOSE_LEMA_NAME = "Jose Lema";
  public static final Gender JOSE_LEMA_GENDER = Gender.MALE;
  public static final int JOSE_LEMA_AGE = 35;
  public static final String JOSE_LEMA_IDENTIFICATION = "1002456786";
  public static final String JOSE_LEMA_ADDRESS = "Otavalo sn y principal";
  public static final String JOSE_LEMA_PHONE = "098254785";
  public static final String JOSE_LEMA_PASSWORD_HASH =
      "$2a$10$JoseLemaFakeSalt012345JoseLemaFakeHashNotARealBcrypt1";
  public static final String MARIANELA_MONTALVO_NAME = "Marianela Montalvo";
  public static final Gender MARIANELA_MONTALVO_GENDER = Gender.FEMALE;
  public static final int MARIANELA_MONTALVO_AGE = 30;
  public static final String MARIANELA_MONTALVO_IDENTIFICATION = "1712345675";
  public static final String MARIANELA_MONTALVO_ADDRESS = "Amazonas y NNUU";
  public static final String MARIANELA_MONTALVO_PHONE = "097548965";
  public static final String JUAN_OSORIO_IDENTIFICATION = "1723456784";

  private int age = JOSE_LEMA_AGE;
  private String identification = JOSE_LEMA_IDENTIFICATION;

  private CustomerTestBuilder() {}

  public static CustomerTestBuilder aCustomer() {
    return new CustomerTestBuilder();
  }

  public CustomerTestBuilder withAge(int age) {
    this.age = age;
    return this;
  }

  public CustomerTestBuilder withIdentification(String identification) {
    this.identification = identification;
    return this;
  }

  public Customer build() {
    return Customer.register(
        JOSE_LEMA_NAME,
        JOSE_LEMA_GENDER,
        age,
        new Identification(identification),
        JOSE_LEMA_ADDRESS,
        JOSE_LEMA_PHONE,
        JOSE_LEMA_PASSWORD_HASH);
  }
}
