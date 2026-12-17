package io.github.liquibaseui.core.domain.user;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/**
 * Outcome of a login attempt. From {@code loginDecision}, {@link Outcome#ALLOWED} means the password
 * may be checked; from {@code authenticate}, it means the password was verified. Every other
 * outcome must be shown to the user as the same generic failure (no username enumeration, no lock
 * disclosure) and may be written to the server log.
 */
public record LoginDecision(Outcome outcome, Optional<UserAccount> account, Optional<Instant> retryAt) {

  public enum Outcome {
    ALLOWED,
    UNKNOWN_USER,
    DISABLED,
    LOCKED,
    THROTTLED,
    BAD_CREDENTIALS
  }

  public LoginDecision {
    Objects.requireNonNull(outcome, "outcome is required");
    Objects.requireNonNull(account, "account is required");
    Objects.requireNonNull(retryAt, "retryAt is required");
  }

  public static LoginDecision allowed(UserAccount account) {
    return new LoginDecision(Outcome.ALLOWED, Optional.of(account), Optional.empty());
  }

  public static LoginDecision unknownUser() {
    return new LoginDecision(Outcome.UNKNOWN_USER, Optional.empty(), Optional.empty());
  }

  public static LoginDecision rejected(Outcome outcome, UserAccount account, Instant retryAt) {
    return new LoginDecision(outcome, Optional.of(account), Optional.ofNullable(retryAt));
  }

  public boolean allowed() {
    return outcome == Outcome.ALLOWED;
  }
}
