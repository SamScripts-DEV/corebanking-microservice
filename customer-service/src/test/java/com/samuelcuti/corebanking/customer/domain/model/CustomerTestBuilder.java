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
  public static final String MARIANELA_MONTALVO_PASSWORD_HASH =
      "$2a$10$MarianelaFakeSalt12345MarianelaFakeHashNotARealBcrypt";
  public static final String JUAN_OSORIO_IDENTIFICATION = "1723456784";

  private String name = JOSE_LEMA_NAME;
  private Gender gender = JOSE_LEMA_GENDER;
  private int age = JOSE_LEMA_AGE;
  private String identification = JOSE_LEMA_IDENTIFICATION;
  private String address = JOSE_LEMA_ADDRESS;
  private String phone = JOSE_LEMA_PHONE;
  private String passwordHash = JOSE_LEMA_PASSWORD_HASH;

  private CustomerTestBuilder() {}

  public static CustomerTestBuilder aCustomer() {
    return new CustomerTestBuilder();
  }

  public static CustomerTestBuilder aMarianelaMontalvo() {
    CustomerTestBuilder builder = new CustomerTestBuilder();
    builder.name = MARIANELA_MONTALVO_NAME;
    builder.gender = MARIANELA_MONTALVO_GENDER;
    builder.age = MARIANELA_MONTALVO_AGE;
    builder.identification = MARIANELA_MONTALVO_IDENTIFICATION;
    builder.address = MARIANELA_MONTALVO_ADDRESS;
    builder.phone = MARIANELA_MONTALVO_PHONE;
    builder.passwordHash = MARIANELA_MONTALVO_PASSWORD_HASH;
    return builder;
  }

  public static String passwordHashOf(Customer customer) {
    return customer.passwordHash();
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
        name, gender, age, new Identification(identification), address, phone, passwordHash);
  }
}
