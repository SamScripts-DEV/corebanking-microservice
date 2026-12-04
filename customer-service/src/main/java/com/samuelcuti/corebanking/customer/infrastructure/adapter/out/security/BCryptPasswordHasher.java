package com.samuelcuti.corebanking.customer.infrastructure.adapter.out.security;

import com.samuelcuti.corebanking.customer.application.port.out.PasswordHasher;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;

@Component
public final class BCryptPasswordHasher implements PasswordHasher {

  private static final int STRENGTH = 10;

  private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(STRENGTH);

  @Override
  public String hash(String rawPassword) {
    return encoder.encode(rawPassword);
  }
}
