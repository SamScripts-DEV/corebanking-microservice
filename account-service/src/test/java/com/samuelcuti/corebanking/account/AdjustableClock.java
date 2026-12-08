package com.samuelcuti.corebanking.account;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;

final class AdjustableClock extends Clock {

  private static final Clock SYSTEM_UTC = Clock.systemUTC();

  private final AtomicReference<Clock> current = new AtomicReference<>(SYSTEM_UTC);

  void fixAt(Instant instant) {
    current.set(Clock.fixed(instant, ZoneOffset.UTC));
  }

  void resume() {
    current.set(SYSTEM_UTC);
  }

  @Override
  public ZoneId getZone() {
    return current.get().getZone();
  }

  @Override
  public Clock withZone(ZoneId zone) {
    return current.get().withZone(zone);
  }

  @Override
  public Instant instant() {
    return current.get().instant();
  }
}
