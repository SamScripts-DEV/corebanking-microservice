package com.samuelcuti.corebanking.customer.domain.model;

import com.samuelcuti.corebanking.customer.domain.exception.InvalidAgeException;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Inheritance;
import jakarta.persistence.InheritanceType;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

@Entity
@Table(name = "person")
@Inheritance(strategy = InheritanceType.JOINED)
public abstract class Person {

  private static final int NAME_MAX_LENGTH = 100;
  private static final int GENDER_MAX_LENGTH = 6;
  private static final int ADDRESS_MAX_LENGTH = 200;
  private static final int PHONE_MAX_LENGTH = 10;
  private static final int MIN_AGE = 18;
  private static final int MAX_AGE = 120;

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "name", nullable = false, length = NAME_MAX_LENGTH)
  private String name;

  @Enumerated(EnumType.STRING)
  @Column(name = "gender", nullable = false, length = GENDER_MAX_LENGTH)
  private Gender gender;

  @Column(name = "age", nullable = false)
  private int age;

  @Embedded private Identification identification;

  @Column(name = "address", nullable = false, length = ADDRESS_MAX_LENGTH)
  private String address;

  @Column(name = "phone", nullable = false, length = PHONE_MAX_LENGTH)
  private String phone;

  @Version
  @Column(name = "lock_version", nullable = false)
  private long lockVersion;

  protected Person() {}

  protected Person(
      String name,
      Gender gender,
      int age,
      Identification identification,
      String address,
      String phone) {
    assignPersonalData(name, gender, age, identification, address, phone);
  }

  protected void changePersonalData(
      String name,
      Gender gender,
      int age,
      Identification identification,
      String address,
      String phone) {
    assignPersonalData(name, gender, age, identification, address, phone);
  }

  private void assignPersonalData(
      String name,
      Gender gender,
      int age,
      Identification identification,
      String address,
      String phone) {
    ensureAdultAge(age);
    this.name = name;
    this.gender = gender;
    this.age = age;
    this.identification = identification;
    this.address = address;
    this.phone = phone;
  }

  private static void ensureAdultAge(int age) {
    if (age < MIN_AGE || age > MAX_AGE) {
      throw new InvalidAgeException(age);
    }
  }

  protected Long id() {
    return id;
  }

  public String name() {
    return name;
  }

  public Gender gender() {
    return gender;
  }

  public int age() {
    return age;
  }

  public Identification identification() {
    return identification;
  }

  public String address() {
    return address;
  }

  public String phone() {
    return phone;
  }
}
