package com.samuelcuti.corebanking.customer.infrastructure.adapter.out.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

class BCryptPasswordHasherTest {

  private static final String JOSE_LEMA_PASSWORD = "1234";
  private static final String BCRYPT_COST_10_HASH = "^\\$2[aby]\\$10\\$[./A-Za-z0-9]{53}$";
  private static final int BCRYPT_MAX_PASSWORD_BYTES = 72;

  private final BCryptPasswordHasher hasher = new BCryptPasswordHasher();

  @Test
  void hashesPasswordWithBcryptFormatAndCost10() {
    String hash = hasher.hash(JOSE_LEMA_PASSWORD);

    assertThat(hash).isNotEqualTo(JOSE_LEMA_PASSWORD).matches(BCRYPT_COST_10_HASH);
  }

  @Test
  void producesHashThatMatchesRawPassword() {
    String hash = hasher.hash(JOSE_LEMA_PASSWORD);

    assertThat(new BCryptPasswordEncoder().matches(JOSE_LEMA_PASSWORD, hash)).isTrue();
  }

  @Test
  void producesDifferentHashesForSamePasswordBecauseOfRandomSalt() {
    assertThat(hasher.hash(JOSE_LEMA_PASSWORD)).isNotEqualTo(hasher.hash(JOSE_LEMA_PASSWORD));
  }

  @Test
  void rejectsPasswordOf72CharactersThatExceeds72Bytes() {
    String multibytePassword = "ñ".repeat(BCRYPT_MAX_PASSWORD_BYTES);

    assertThatIllegalArgumentException().isThrownBy(() -> hasher.hash(multibytePassword));
  }
}
