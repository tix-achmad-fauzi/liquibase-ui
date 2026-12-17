package io.github.liquibaseui.core.service;

import io.github.liquibaseui.core.domain.user.LoginDecision;
import io.github.liquibaseui.core.domain.user.LoginPolicy;
import io.github.liquibaseui.core.domain.user.Role;
import io.github.liquibaseui.core.domain.user.UserAccount;
import io.github.liquibaseui.core.domain.user.UserId;
import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.error.ErrorCode;
import io.github.liquibaseui.core.port.ClockPort;
import io.github.liquibaseui.core.port.PasswordHasher;
import io.github.liquibaseui.core.port.UserAccountRepository;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Local users, the two roles and login throttling for the shared server (docs/v7/TECH.md §5,
 * ADR-029).
 *
 * <p>Authorization lives here, not only in the UI: every ADMIN action takes the acting user's id and
 * fails with {@code ACCESS_DENIED} unless that user is an enabled ADMIN. The last enabled ADMIN can
 * never be disabled or demoted ({@code LAST_ADMIN_REQUIRED}).
 *
 * <p>Passwords are {@code char[]} and are wiped on every path. Read-modify-write sequences run under
 * one lock (single server node); password hashing runs outside it.
 */
public class UserAccountService {

  public static final int MIN_PASSWORD_LENGTH = 12;
  public static final int MAX_PASSWORD_LENGTH = 128;

  private static final char[] DUMMY_PASSWORD = "liquibase-ui-timing-equalizer".toCharArray();

  private final UserAccountRepository repository;
  private final PasswordHasher passwordHasher;
  private final ClockPort clock;
  private final LoginPolicy loginPolicy;
  private final Object mutationLock = new Object();
  private volatile String dummyHash;

  public UserAccountService(
      UserAccountRepository repository,
      PasswordHasher passwordHasher,
      ClockPort clock,
      LoginPolicy loginPolicy
  ) {
    this.repository = Objects.requireNonNull(repository, "repository is required");
    this.passwordHasher = Objects.requireNonNull(passwordHasher, "passwordHasher is required");
    this.clock = Objects.requireNonNull(clock, "clock is required");
    this.loginPolicy = Objects.requireNonNull(loginPolicy, "loginPolicy is required");
  }

  // ---- Queries ------------------------------------------------------------------------------

  public long count() {
    return repository.count();
  }

  /** First-ADMIN setup is open only while no user exists. */
  public boolean isSetupOpen() {
    return repository.count() == 0;
  }

  public Optional<UserAccount> findByUsername(String username) {
    String normalized = UserAccount.normalizeUsername(username);
    if (!UserAccount.USERNAME_PATTERN.matcher(normalized).matches()) {
      return Optional.empty();
    }
    return repository.findByUsername(normalized);
  }

  public Optional<UserAccount> findById(UserId id) {
    return repository.findById(Objects.requireNonNull(id, "id is required"));
  }

  public List<UserAccount> listUsers(UserId actorId) {
    requireAdmin(actorId);
    return repository.findAll();
  }

  // ---- Account lifecycle --------------------------------------------------------------------

  /** Creates the first ADMIN; fails with {@code SETUP_ALREADY_COMPLETED} once any user exists. */
  public UserAccount createFirstAdmin(String username, char[] password) {
    try {
      if (!isSetupOpen()) {
        throw new CoreException(ErrorCode.SETUP_ALREADY_COMPLETED, "Initial ADMIN already exists");
      }
      String normalized = validUsername(username);
      requirePasswordPolicy(normalized, password);
      UserAccount account = UserAccount.create(normalized, passwordHasher.hash(password), Role.ADMIN);
      repository.insertFirstAdmin(account);
      return account;
    } finally {
      wipe(password);
    }
  }

  public UserAccount createUser(UserId actorId, String username, char[] password, Role role) {
    try {
      requireAdmin(actorId);
      Objects.requireNonNull(role, "role is required");
      String normalized = validUsername(username);
      if (repository.findByUsername(normalized).isPresent()) {
        throw new CoreException(ErrorCode.USERNAME_TAKEN, "Username already exists: " + normalized);
      }
      requirePasswordPolicy(normalized, password);
      UserAccount account = UserAccount.create(normalized, passwordHasher.hash(password), role);
      repository.insert(account);
      return account;
    } finally {
      wipe(password);
    }
  }

  public UserAccount disable(UserId actorId, UserId targetId) {
    synchronized (mutationLock) {
      requireAdmin(actorId);
      UserAccount target = requireUser(targetId);
      if (isLastEnabledAdmin(target)) {
        throw new CoreException(ErrorCode.LAST_ADMIN_REQUIRED, "Cannot disable the last enabled ADMIN");
      }
      return save(target.withEnabled(false));
    }
  }

  public UserAccount enable(UserId actorId, UserId targetId) {
    synchronized (mutationLock) {
      requireAdmin(actorId);
      return save(requireUser(targetId).withEnabled(true));
    }
  }

  public UserAccount changeRole(UserId actorId, UserId targetId, Role role) {
    Objects.requireNonNull(role, "role is required");
    synchronized (mutationLock) {
      requireAdmin(actorId);
      UserAccount target = requireUser(targetId);
      if (role != Role.ADMIN && isLastEnabledAdmin(target)) {
        throw new CoreException(ErrorCode.LAST_ADMIN_REQUIRED, "Cannot demote the last enabled ADMIN");
      }
      return save(target.withRole(role));
    }
  }

  /** Clears failed logins and any lock. */
  public UserAccount unlock(UserId actorId, UserId targetId) {
    synchronized (mutationLock) {
      requireAdmin(actorId);
      return save(requireUser(targetId).withLoginStateCleared());
    }
  }

  public UserAccount resetPassword(UserId actorId, UserId targetId, char[] newPassword) {
    try {
      requireAdmin(actorId);
      UserAccount target = requireUser(targetId);
      requirePasswordPolicy(target.username(), newPassword);
      String hash = passwordHasher.hash(newPassword);
      synchronized (mutationLock) {
        return save(requireUser(targetId).withPasswordHash(hash));
      }
    } finally {
      wipe(newPassword);
    }
  }

  /** A user changes their own theme ({@code light} or {@code dark}). */
  public UserAccount changeTheme(UserId userId, String themeId) {
    if (themeId == null || !UserAccount.THEMES.contains(themeId)) {
      throw new CoreException(ErrorCode.VALIDATION_FAILED, "Unknown theme: " + themeId);
    }
    synchronized (mutationLock) {
      return save(requireUser(userId).withThemeId(themeId));
    }
  }

  // ---- Login --------------------------------------------------------------------------------

  /**
   * Verifies a login attempt end to end: decision, constant-cost password check, then recording the
   * success or failure. Returns {@code ALLOWED} only when the password was verified.
   */
  public LoginDecision authenticate(String username, char[] password) {
    char[] candidate = password == null ? new char[0] : password;
    try {
      LoginDecision decision = loginDecision(username);
      if (!decision.allowed()) {
        passwordHasher.verify(dummyHash(), candidate);
        return decision;
      }
      UserAccount account = decision.account().orElseThrow();
      if (passwordHasher.verify(account.passwordHash(), candidate)) {
        return LoginDecision.allowed(recordLoginSuccess(account.id()));
      }
      UserAccount failed = recordLoginFailure(account.id());
      return LoginDecision.rejected(LoginDecision.Outcome.BAD_CREDENTIALS, failed, null);
    } finally {
      wipe(candidate);
    }
  }

  /** Whether the password of {@code username} may be checked now (TECH §5.4 steps 1–3). */
  public LoginDecision loginDecision(String username) {
    Optional<UserAccount> found = findByUsername(username);
    if (found.isEmpty()) {
      return LoginDecision.unknownUser();
    }
    UserAccount account = found.get();
    Instant now = clock.now();
    if (!account.enabled()) {
      return LoginDecision.rejected(LoginDecision.Outcome.DISABLED, account, null);
    }
    if (account.isLockedAt(now)) {
      Instant retryAt = account.requiresAdminUnlock() ? null : account.lockedUntil();
      return LoginDecision.rejected(LoginDecision.Outcome.LOCKED, account, retryAt);
    }
    Instant nextAttempt = loginPolicy.nextAttemptAllowedAt(account.failedLoginCount(), account.lastFailedLoginAt());
    if (nextAttempt != null && now.isBefore(nextAttempt)) {
      return LoginDecision.rejected(LoginDecision.Outcome.THROTTLED, account, nextAttempt);
    }
    return LoginDecision.allowed(account);
  }

  public UserAccount recordLoginSuccess(UserId userId) {
    synchronized (mutationLock) {
      return save(requireUser(userId).withLoginStateCleared());
    }
  }

  /**
   * Counts a failed password check; at the lock threshold locks the account until an ADMIN unlocks
   * it, or for a limited time when it is the last enabled ADMIN.
   */
  public UserAccount recordLoginFailure(UserId userId) {
    synchronized (mutationLock) {
      UserAccount account = requireUser(userId);
      Instant now = clock.now();
      int failures = account.failedLoginCount() + 1;
      Instant lockedUntil = account.lockedUntil();
      if (failures >= loginPolicy.lockAfterFailures()) {
        lockedUntil = isLastEnabledAdmin(account)
            ? now.plus(loginPolicy.lastAdminLockDuration())
            : UserAccount.LOCKED_UNTIL_ADMIN_UNLOCK;
      }
      return save(account.withLoginFailures(failures, now, lockedUntil));
    }
  }

  // ---- Helpers ------------------------------------------------------------------------------

  private UserAccount requireAdmin(UserId actorId) {
    Objects.requireNonNull(actorId, "actorId is required");
    UserAccount actor = repository.findById(actorId)
        .orElseThrow(() -> new CoreException(ErrorCode.ACCESS_DENIED, "Unknown acting user"));
    if (!actor.isEnabledAdmin()) {
      throw new CoreException(ErrorCode.ACCESS_DENIED, "ADMIN role required");
    }
    return actor;
  }

  private UserAccount requireUser(UserId id) {
    Objects.requireNonNull(id, "user id is required");
    return repository.findById(id)
        .orElseThrow(() -> new CoreException(ErrorCode.USER_NOT_FOUND, "User not found: " + id.value()));
  }

  private boolean isLastEnabledAdmin(UserAccount account) {
    return account.isEnabledAdmin()
        && repository.findAll().stream().filter(UserAccount::isEnabledAdmin).count() == 1;
  }

  private UserAccount save(UserAccount account) {
    repository.update(account);
    return account;
  }

  private static String validUsername(String username) {
    String normalized = UserAccount.normalizeUsername(username);
    if (!UserAccount.USERNAME_PATTERN.matcher(normalized).matches()) {
      throw new CoreException(
          ErrorCode.USERNAME_INVALID,
          "Username must be 3-32 characters: lower-case letters, digits, '.', '_' or '-', starting with a letter or digit"
      );
    }
    return normalized;
  }

  private static void requirePasswordPolicy(String normalizedUsername, char[] password) {
    if (password == null) {
      throw new CoreException(ErrorCode.PASSWORD_POLICY_VIOLATION, "Password is required");
    }
    if (password.length < MIN_PASSWORD_LENGTH || password.length > MAX_PASSWORD_LENGTH) {
      throw new CoreException(
          ErrorCode.PASSWORD_POLICY_VIOLATION,
          "Password must be " + MIN_PASSWORD_LENGTH + "-" + MAX_PASSWORD_LENGTH + " characters"
      );
    }
    if (equalsIgnoreCase(password, normalizedUsername)) {
      throw new CoreException(ErrorCode.PASSWORD_POLICY_VIOLATION, "Password must not equal the username");
    }
  }

  private static boolean equalsIgnoreCase(char[] password, String username) {
    if (password.length != username.length()) {
      return false;
    }
    for (int index = 0; index < password.length; index++) {
      if (Character.toLowerCase(password[index]) != username.charAt(index)) {
        return false;
      }
    }
    return true;
  }

  private String dummyHash() {
    String hash = dummyHash;
    if (hash == null) {
      hash = passwordHasher.hash(DUMMY_PASSWORD.clone());
      dummyHash = hash;
    }
    return hash;
  }

  private static void wipe(char[] password) {
    if (password != null) {
      Arrays.fill(password, '\0');
    }
  }
}
