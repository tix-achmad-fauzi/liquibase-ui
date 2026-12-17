package io.github.liquibaseui.core.domain.user;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

/**
 * Failed-login throttling and lockout thresholds (docs/v7/TECH.md §5.4).
 *
 * <p>From {@code delayAfterFailures} consecutive failures on, the next attempt is accepted no earlier
 * than {@code lastFailedLoginAt + min(2^(n - delayAfterFailures) s, maxDelay)}. At
 * {@code lockAfterFailures} the account locks: until an ADMIN unlocks it, or — for the last enabled
 * ADMIN — for {@code lastAdminLockDuration}.
 */
public record LoginPolicy(
    int delayAfterFailures,
    Duration maxDelay,
    int lockAfterFailures,
    Duration lastAdminLockDuration
) {

  private static final int MAX_SHIFT = 30;

  public LoginPolicy {
    if (delayAfterFailures < 1) {
      throw new IllegalArgumentException("delayAfterFailures must be >= 1");
    }
    if (lockAfterFailures <= delayAfterFailures) {
      throw new IllegalArgumentException("lockAfterFailures must be greater than delayAfterFailures");
    }
    requirePositive(maxDelay, "maxDelay");
    requirePositive(lastAdminLockDuration, "lastAdminLockDuration");
  }

  public static LoginPolicy defaults() {
    return new LoginPolicy(3, Duration.ofSeconds(60), 10, Duration.ofMinutes(15));
  }

  /** Earliest instant the next attempt is accepted, or {@code null} when not throttled. */
  public Instant nextAttemptAllowedAt(int failedLoginCount, Instant lastFailedLoginAt) {
    if (failedLoginCount < delayAfterFailures || lastFailedLoginAt == null) {
      return null;
    }
    int shift = Math.min(failedLoginCount - delayAfterFailures, MAX_SHIFT);
    Duration delay = Duration.ofSeconds(1L << shift);
    return lastFailedLoginAt.plus(delay.compareTo(maxDelay) > 0 ? maxDelay : delay);
  }

  private static void requirePositive(Duration value, String name) {
    Objects.requireNonNull(value, name + " is required");
    if (value.isZero() || value.isNegative()) {
      throw new IllegalArgumentException(name + " must be > 0");
    }
  }
}
