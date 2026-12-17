package io.github.liquibaseui.core.domain.user;

import java.time.Instant;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * A local user of the shared server (docs/v7/TECH.md §5.2).
 *
 * <p>{@code username} is stored lower-case. {@code passwordHash} is an encoded Argon2id hash, never
 * a password. Lockout state: {@code lockedUntil == null} means not locked, a future instant is a
 * timed lock, and {@link #LOCKED_UNTIL_ADMIN_UNLOCK} means an ADMIN must unlock the account.
 */
public record UserAccount(
    UserId id,
    String username,
    String passwordHash,
    Role role,
    boolean enabled,
    String themeId,
    int failedLoginCount,
    Instant lastFailedLoginAt,
    Instant lockedUntil
) {

  public static final Pattern USERNAME_PATTERN = Pattern.compile("^[a-z0-9][a-z0-9._-]{2,31}$");
  public static final String THEME_LIGHT = "light";
  public static final String THEME_DARK = "dark";
  public static final Set<String> THEMES = Set.of(THEME_LIGHT, THEME_DARK);
  public static final Instant LOCKED_UNTIL_ADMIN_UNLOCK = Instant.MAX;

  public UserAccount {
    Objects.requireNonNull(id, "id is required");
    Objects.requireNonNull(username, "username is required");
    if (!USERNAME_PATTERN.matcher(username).matches()) {
      throw new IllegalArgumentException("username must be normalized and match " + USERNAME_PATTERN.pattern());
    }
    Objects.requireNonNull(passwordHash, "passwordHash is required");
    if (passwordHash.isBlank()) {
      throw new IllegalArgumentException("passwordHash must not be blank");
    }
    Objects.requireNonNull(role, "role is required");
    Objects.requireNonNull(themeId, "themeId is required");
    if (!THEMES.contains(themeId)) {
      throw new IllegalArgumentException("themeId must be one of " + THEMES);
    }
    if (failedLoginCount < 0) {
      throw new IllegalArgumentException("failedLoginCount must be >= 0");
    }
  }

  /** New enabled account with the light theme and no failed logins. */
  public static UserAccount create(String username, String passwordHash, Role role) {
    return new UserAccount(UserId.random(), username, passwordHash, role, true, THEME_LIGHT, 0, null, null);
  }

  /** Lower-cases and trims a username; does not validate it. */
  public static String normalizeUsername(String username) {
    return username == null ? "" : username.trim().toLowerCase(Locale.ROOT);
  }

  public boolean isLockedAt(Instant now) {
    Objects.requireNonNull(now, "now is required");
    return lockedUntil != null && now.isBefore(lockedUntil);
  }

  public boolean requiresAdminUnlock() {
    return LOCKED_UNTIL_ADMIN_UNLOCK.equals(lockedUntil);
  }

  public boolean isEnabledAdmin() {
    return enabled && role == Role.ADMIN;
  }

  public UserAccount withPasswordHash(String value) {
    return new UserAccount(id, username, value, role, enabled, themeId, failedLoginCount, lastFailedLoginAt, lockedUntil);
  }

  public UserAccount withRole(Role value) {
    return new UserAccount(id, username, passwordHash, value, enabled, themeId, failedLoginCount, lastFailedLoginAt, lockedUntil);
  }

  public UserAccount withEnabled(boolean value) {
    return new UserAccount(id, username, passwordHash, role, value, themeId, failedLoginCount, lastFailedLoginAt, lockedUntil);
  }

  public UserAccount withThemeId(String value) {
    return new UserAccount(id, username, passwordHash, role, enabled, value, failedLoginCount, lastFailedLoginAt, lockedUntil);
  }

  public UserAccount withLoginFailures(int count, Instant lastFailedAt, Instant lockUntil) {
    return new UserAccount(id, username, passwordHash, role, enabled, themeId, count, lastFailedAt, lockUntil);
  }

  /** Clears failure count, last failure and any lock. */
  public UserAccount withLoginStateCleared() {
    return withLoginFailures(0, null, null);
  }

  /** Never expose the hash in logs or debugger output. */
  @Override
  public String toString() {
    return "UserAccount[id=" + id + ", username=" + username + ", role=" + role + ", enabled=" + enabled
        + ", themeId=" + themeId + ", failedLoginCount=" + failedLoginCount + ", lockedUntil=" + lockedUntil + "]";
  }
}
