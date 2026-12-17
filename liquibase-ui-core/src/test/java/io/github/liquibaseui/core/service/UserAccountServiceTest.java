package io.github.liquibaseui.core.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.liquibaseui.core.domain.user.LoginDecision;
import io.github.liquibaseui.core.domain.user.LoginDecision.Outcome;
import io.github.liquibaseui.core.domain.user.LoginPolicy;
import io.github.liquibaseui.core.domain.user.Role;
import io.github.liquibaseui.core.domain.user.UserAccount;
import io.github.liquibaseui.core.domain.user.UserId;
import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.error.ErrorCode;
import io.github.liquibaseui.core.port.ClockPort;
import io.github.liquibaseui.core.port.PasswordHasher;
import io.github.liquibaseui.core.port.UserAccountRepository;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class UserAccountServiceTest {

  private static final String ADMIN_PASSWORD = "admin-password-1";
  private static final String OPERATOR_PASSWORD = "operator-password-1";

  private InMemoryUserAccountRepository repository;
  private RecordingPasswordHasher hasher;
  private MutableClock clock;
  private UserAccountService service;

  @BeforeEach
  void setUp() {
    repository = new InMemoryUserAccountRepository();
    hasher = new RecordingPasswordHasher();
    clock = new MutableClock(Instant.parse("2026-12-09T10:00:00Z"));
    service = new UserAccountService(repository, hasher, clock, LoginPolicy.defaults());
  }

  // ---- First ADMIN -----------------------------------------------------------------------------

  @Test
  void createFirstAdmin_whenNoUsers_createsNormalizedAdminWithHashOnly() {
    char[] password = ADMIN_PASSWORD.toCharArray();

    UserAccount admin = service.createFirstAdmin("  Alice ", password);

    assertThat(admin.username()).isEqualTo("alice");
    assertThat(admin.role()).isEqualTo(Role.ADMIN);
    assertThat(admin.enabled()).isTrue();
    assertThat(admin.themeId()).isEqualTo(UserAccount.THEME_LIGHT);
    assertThat(admin.passwordHash()).isNotEqualTo(ADMIN_PASSWORD).startsWith("hash:");
    assertThat(password).containsOnly('\0');
    assertThat(service.isSetupOpen()).isFalse();
  }

  @Test
  void createFirstAdmin_whenUserExists_failsWithSetupAlreadyCompleted() {
    service.createFirstAdmin("alice", ADMIN_PASSWORD.toCharArray());
    char[] password = "another-password".toCharArray();

    assertCode(() -> service.createFirstAdmin("mallory", password), ErrorCode.SETUP_ALREADY_COMPLETED);
    assertThat(password).containsOnly('\0');
    assertThat(repository.count()).isEqualTo(1);
  }

  @Test
  void createFirstAdmin_whenRepositoryReportsRace_propagatesSetupAlreadyCompleted() {
    repository.failFirstAdminInsert = true;

    assertCode(() -> service.createFirstAdmin("alice", ADMIN_PASSWORD.toCharArray()), ErrorCode.SETUP_ALREADY_COMPLETED);
  }

  @Test
  void isSetupOpen_onlyWhileNoUserExists() {
    assertThat(service.isSetupOpen()).isTrue();
    assertThat(service.count()).isZero();

    service.createFirstAdmin("alice", ADMIN_PASSWORD.toCharArray());

    assertThat(service.isSetupOpen()).isFalse();
    assertThat(service.count()).isEqualTo(1);
  }

  // ---- Username and password policy --------------------------------------------------------------

  @Test
  void createFirstAdmin_whenUsernameInvalid_failsWithUsernameInvalid() {
    for (String username : new String[] {null, "", "ab", "-alice", "alice smith", "alice@corp", "a".repeat(33)}) {
      char[] password = ADMIN_PASSWORD.toCharArray();
      assertCode(() -> service.createFirstAdmin(username, password), ErrorCode.USERNAME_INVALID);
      assertThat(password).containsOnly('\0');
    }
    assertThat(service.isSetupOpen()).isTrue();
  }

  @Test
  void createFirstAdmin_whenPasswordViolatesPolicy_failsAndWipes() {
    String[] invalid = {"short-pw", "x".repeat(129), "Alice.Admin1"};
    for (String value : invalid) {
      char[] password = value.toCharArray();
      assertCode(() -> service.createFirstAdmin("alice.admin1", password), ErrorCode.PASSWORD_POLICY_VIOLATION);
      assertThat(password).containsOnly('\0');
    }
    assertCode(() -> service.createFirstAdmin("alice", null), ErrorCode.PASSWORD_POLICY_VIOLATION);
  }

  @Test
  void createFirstAdmin_whenPasswordAtBounds_isAccepted() {
    assertThat(service.createFirstAdmin("alice", "x".repeat(12).toCharArray())).isNotNull();
    UserId admin = service.findByUsername("alice").orElseThrow().id();

    assertThat(service.createUser(admin, "bob", "y".repeat(128).toCharArray(), Role.OPERATOR)).isNotNull();
  }

  // ---- ADMIN actions -----------------------------------------------------------------------------

  @Test
  void createUser_whenActorIsAdmin_createsOperator() {
    UserId admin = firstAdmin();
    char[] password = OPERATOR_PASSWORD.toCharArray();

    UserAccount operator = service.createUser(admin, "Bob", password, Role.OPERATOR);

    assertThat(operator.username()).isEqualTo("bob");
    assertThat(operator.role()).isEqualTo(Role.OPERATOR);
    assertThat(password).containsOnly('\0');
    assertThat(service.listUsers(admin)).extracting(UserAccount::username).containsExactly("alice", "bob");
  }

  @Test
  void adminActions_whenActorIsNotEnabledAdmin_failWithAccessDenied() {
    UserId admin = firstAdmin();
    UserId operator = service.createUser(admin, "bob", OPERATOR_PASSWORD.toCharArray(), Role.OPERATOR).id();
    UserId otherAdmin = service.createUser(admin, "carol", ADMIN_PASSWORD.toCharArray(), Role.ADMIN).id();
    service.disable(admin, otherAdmin);
    UserId unknown = UserId.random();

    for (UserId actor : List.of(operator, otherAdmin, unknown)) {
      char[] password = OPERATOR_PASSWORD.toCharArray();
      assertCode(() -> service.createUser(actor, "dave", password, Role.OPERATOR), ErrorCode.ACCESS_DENIED);
      assertThat(password).containsOnly('\0');
      assertCode(() -> service.disable(actor, admin), ErrorCode.ACCESS_DENIED);
      assertCode(() -> service.enable(actor, admin), ErrorCode.ACCESS_DENIED);
      assertCode(() -> service.unlock(actor, admin), ErrorCode.ACCESS_DENIED);
      assertCode(() -> service.changeRole(actor, admin, Role.OPERATOR), ErrorCode.ACCESS_DENIED);
      assertCode(() -> service.resetPassword(actor, admin, ADMIN_PASSWORD.toCharArray()), ErrorCode.ACCESS_DENIED);
      assertCode(() -> service.listUsers(actor), ErrorCode.ACCESS_DENIED);
    }
  }

  @Test
  void createUser_whenUsernameTakenCaseInsensitively_failsWithUsernameTaken() {
    UserId admin = firstAdmin();

    assertCode(() -> service.createUser(admin, "ALICE", OPERATOR_PASSWORD.toCharArray(), Role.OPERATOR), ErrorCode.USERNAME_TAKEN);
  }

  @Test
  void disable_whenTargetIsLastEnabledAdmin_failsWithLastAdminRequired() {
    UserId admin = firstAdmin();

    assertCode(() -> service.disable(admin, admin), ErrorCode.LAST_ADMIN_REQUIRED);
    assertThat(service.findById(admin).orElseThrow().enabled()).isTrue();
  }

  @Test
  void disable_whenAnotherEnabledAdminExists_disablesAndEnableRestores() {
    UserId admin = firstAdmin();
    UserId second = service.createUser(admin, "carol", ADMIN_PASSWORD.toCharArray(), Role.ADMIN).id();

    assertThat(service.disable(admin, second).enabled()).isFalse();
    assertCode(() -> service.disable(admin, admin), ErrorCode.LAST_ADMIN_REQUIRED);
    assertThat(service.enable(admin, second).enabled()).isTrue();
  }

  @Test
  void changeRole_whenDemotingLastEnabledAdmin_failsWithLastAdminRequired() {
    UserId admin = firstAdmin();
    UserId operator = service.createUser(admin, "bob", OPERATOR_PASSWORD.toCharArray(), Role.OPERATOR).id();

    assertCode(() -> service.changeRole(admin, admin, Role.OPERATOR), ErrorCode.LAST_ADMIN_REQUIRED);

    assertThat(service.changeRole(admin, operator, Role.ADMIN).role()).isEqualTo(Role.ADMIN);
    assertThat(service.changeRole(admin, admin, Role.OPERATOR).role()).isEqualTo(Role.OPERATOR);
  }

  @Test
  void adminActions_whenTargetUnknown_failWithUserNotFound() {
    UserId admin = firstAdmin();
    UserId unknown = UserId.random();

    assertCode(() -> service.disable(admin, unknown), ErrorCode.USER_NOT_FOUND);
    assertCode(() -> service.unlock(admin, unknown), ErrorCode.USER_NOT_FOUND);
    assertCode(() -> service.resetPassword(admin, unknown, OPERATOR_PASSWORD.toCharArray()), ErrorCode.USER_NOT_FOUND);
    assertCode(() -> service.changeTheme(unknown, UserAccount.THEME_DARK), ErrorCode.USER_NOT_FOUND);
  }

  @Test
  void resetPassword_whenPolicyMet_replacesHashAndWipes() {
    UserId admin = firstAdmin();
    UserId operator = service.createUser(admin, "bob", OPERATOR_PASSWORD.toCharArray(), Role.OPERATOR).id();
    char[] newPassword = "new-operator-password".toCharArray();

    service.resetPassword(admin, operator, newPassword);

    assertThat(newPassword).containsOnly('\0');
    assertThat(service.authenticate("bob", "new-operator-password".toCharArray()).allowed()).isTrue();
    assertThat(service.authenticate("bob", OPERATOR_PASSWORD.toCharArray()).allowed()).isFalse();
  }

  @Test
  void resetPassword_whenPolicyViolated_failsAndWipes() {
    UserId admin = firstAdmin();
    char[] tooShort = "short".toCharArray();

    assertCode(() -> service.resetPassword(admin, admin, tooShort), ErrorCode.PASSWORD_POLICY_VIOLATION);
    assertThat(tooShort).containsOnly('\0');
  }

  @Test
  void changeTheme_acceptsLightAndDarkOnly() {
    UserId admin = firstAdmin();

    assertThat(service.changeTheme(admin, UserAccount.THEME_DARK).themeId()).isEqualTo("dark");
    assertThat(service.findById(admin).orElseThrow().themeId()).isEqualTo("dark");
    assertCode(() -> service.changeTheme(admin, "solarized"), ErrorCode.VALIDATION_FAILED);
    assertCode(() -> service.changeTheme(admin, null), ErrorCode.VALIDATION_FAILED);
  }

  // ---- Login decisions ---------------------------------------------------------------------------

  @Test
  void authenticate_whenPasswordCorrect_allowsAndWipes() {
    firstAdmin();
    char[] password = ADMIN_PASSWORD.toCharArray();

    LoginDecision decision = service.authenticate("ALICE", password);

    assertThat(decision.outcome()).isEqualTo(Outcome.ALLOWED);
    assertThat(decision.account().orElseThrow().username()).isEqualTo("alice");
    assertThat(password).containsOnly('\0');
  }

  @Test
  void authenticate_whenUnknownUser_runsDummyVerifyAndFailsGenerically() {
    int verifiesBefore = hasher.verifyCalls;
    char[] password = "whatever-password".toCharArray();

    LoginDecision decision = service.authenticate("nobody", password);

    assertThat(decision.outcome()).isEqualTo(Outcome.UNKNOWN_USER);
    assertThat(decision.account()).isEmpty();
    assertThat(hasher.verifyCalls).isEqualTo(verifiesBefore + 1);
    assertThat(password).containsOnly('\0');
    assertThat(service.authenticate(null, null).outcome()).isEqualTo(Outcome.UNKNOWN_USER);
  }

  @Test
  void authenticate_whenPasswordWrong_countsFailureAndReturnsBadCredentials() {
    firstAdmin();

    LoginDecision decision = service.authenticate("alice", "wrong-password-1".toCharArray());

    assertThat(decision.outcome()).isEqualTo(Outcome.BAD_CREDENTIALS);
    UserAccount account = service.findByUsername("alice").orElseThrow();
    assertThat(account.failedLoginCount()).isEqualTo(1);
    assertThat(account.lastFailedLoginAt()).isEqualTo(clock.now());
  }

  @Test
  void loginDecision_afterThreeFailures_throttlesWithExponentialDelay() {
    firstAdmin();
    failLogins("alice", 3);

    LoginDecision throttled = service.loginDecision("alice");
    assertThat(throttled.outcome()).isEqualTo(Outcome.THROTTLED);
    assertThat(throttled.retryAt()).contains(clock.now().plusSeconds(1));

    int verifiesBefore = hasher.verifyCalls;
    assertThat(service.authenticate("alice", ADMIN_PASSWORD.toCharArray()).outcome()).isEqualTo(Outcome.THROTTLED);
    assertThat(hasher.verifyCalls).as("throttled attempt still costs one verify").isEqualTo(verifiesBefore + 1);
    assertThat(service.findByUsername("alice").orElseThrow().failedLoginCount())
        .as("throttled attempts are not counted").isEqualTo(3);

    clock.advance(Duration.ofSeconds(1));
    assertThat(service.loginDecision("alice").outcome()).isEqualTo(Outcome.ALLOWED);
  }

  @Test
  void authenticate_whenSucceedingAfterFailures_resetsCounters() {
    firstAdmin();
    failLogins("alice", 3);
    clock.advance(Duration.ofSeconds(1));

    assertThat(service.authenticate("alice", ADMIN_PASSWORD.toCharArray()).allowed()).isTrue();

    UserAccount account = service.findByUsername("alice").orElseThrow();
    assertThat(account.failedLoginCount()).isZero();
    assertThat(account.lastFailedLoginAt()).isNull();
    assertThat(account.lockedUntil()).isNull();
  }

  @Test
  void authenticate_afterTenFailures_locksOperatorUntilAdminUnlocks() {
    UserId admin = firstAdmin();
    UserId operator = service.createUser(admin, "bob", OPERATOR_PASSWORD.toCharArray(), Role.OPERATOR).id();

    failLogins("bob", 10);

    UserAccount locked = service.findById(operator).orElseThrow();
    assertThat(locked.requiresAdminUnlock()).isTrue();
    clock.advance(Duration.ofDays(365));
    LoginDecision decision = service.authenticate("bob", OPERATOR_PASSWORD.toCharArray());
    assertThat(decision.outcome()).isEqualTo(Outcome.LOCKED);
    assertThat(decision.retryAt()).isEmpty();

    service.unlock(admin, operator);

    assertThat(service.authenticate("bob", OPERATOR_PASSWORD.toCharArray()).allowed()).isTrue();
  }

  @Test
  void authenticate_afterTenFailures_locksLastEnabledAdminOnlyTemporarily() {
    firstAdmin();

    failLogins("alice", 10);

    UserAccount locked = service.findByUsername("alice").orElseThrow();
    assertThat(locked.requiresAdminUnlock()).isFalse();
    assertThat(locked.lockedUntil()).isEqualTo(clock.now().plus(Duration.ofMinutes(15)));
    LoginDecision decision = service.loginDecision("alice");
    assertThat(decision.outcome()).isEqualTo(Outcome.LOCKED);
    assertThat(decision.retryAt()).contains(locked.lockedUntil());

    clock.advance(Duration.ofMinutes(15));

    assertThat(service.authenticate("alice", ADMIN_PASSWORD.toCharArray()).allowed()).isTrue();
  }

  @Test
  void authenticate_whenAccountDisabled_failsWithoutCountingFailures() {
    UserId admin = firstAdmin();
    UserId operator = service.createUser(admin, "bob", OPERATOR_PASSWORD.toCharArray(), Role.OPERATOR).id();
    service.disable(admin, operator);

    LoginDecision decision = service.authenticate("bob", OPERATOR_PASSWORD.toCharArray());

    assertThat(decision.outcome()).isEqualTo(Outcome.DISABLED);
    assertThat(service.findById(operator).orElseThrow().failedLoginCount()).isZero();
  }

  // ---- Helpers -----------------------------------------------------------------------------------

  private UserId firstAdmin() {
    return service.createFirstAdmin("alice", ADMIN_PASSWORD.toCharArray()).id();
  }

  private void failLogins(String username, int count) {
    for (int attempt = 0; attempt < count; attempt++) {
      LoginDecision decision = service.loginDecision(username);
      decision.retryAt().ifPresent(retryAt -> clock.set(retryAt));
      assertThat(service.authenticate(username, "wrong-password-1".toCharArray()).outcome())
          .isEqualTo(Outcome.BAD_CREDENTIALS);
    }
  }

  private static void assertCode(org.assertj.core.api.ThrowableAssert.ThrowingCallable call, ErrorCode code) {
    assertThatThrownBy(call)
        .isInstanceOf(CoreException.class)
        .extracting(failure -> ((CoreException) failure).getCode())
        .isEqualTo(code);
  }

  private static final class InMemoryUserAccountRepository implements UserAccountRepository {

    private final Map<UserId, UserAccount> accounts = new LinkedHashMap<>();
    private boolean failFirstAdminInsert;

    @Override
    public long count() {
      return accounts.size();
    }

    @Override
    public Optional<UserAccount> findById(UserId id) {
      return Optional.ofNullable(accounts.get(id));
    }

    @Override
    public Optional<UserAccount> findByUsername(String normalizedUsername) {
      return accounts.values().stream().filter(value -> value.username().equals(normalizedUsername)).findFirst();
    }

    @Override
    public List<UserAccount> findAll() {
      List<UserAccount> all = new ArrayList<>(accounts.values());
      all.sort(Comparator.comparing(UserAccount::username));
      return all;
    }

    @Override
    public void insert(UserAccount account) {
      if (findByUsername(account.username()).isPresent()) {
        throw new CoreException(ErrorCode.USERNAME_TAKEN, "duplicate");
      }
      accounts.put(account.id(), account);
    }

    @Override
    public void update(UserAccount account) {
      if (!accounts.containsKey(account.id())) {
        throw new CoreException(ErrorCode.USER_NOT_FOUND, "missing");
      }
      accounts.put(account.id(), account);
    }

    @Override
    public void insertFirstAdmin(UserAccount account) {
      if (failFirstAdminInsert || !accounts.isEmpty()) {
        throw new CoreException(ErrorCode.SETUP_ALREADY_COMPLETED, "exists");
      }
      accounts.put(account.id(), account);
    }
  }

  /** Reversible fake: "hash:" + password reversed. Wipes inputs like the real port. */
  private static final class RecordingPasswordHasher implements PasswordHasher {

    private int verifyCalls;

    @Override
    public String hash(char[] password) {
      String hash = "hash:" + new StringBuilder(new String(password)).reverse();
      Arrays.fill(password, '\0');
      return hash;
    }

    @Override
    public boolean verify(String encodedHash, char[] password) {
      verifyCalls++;
      boolean matches = encodedHash.equals("hash:" + new StringBuilder(new String(password)).reverse());
      Arrays.fill(password, '\0');
      return matches;
    }
  }

  private static final class MutableClock implements ClockPort {

    private Instant now;

    private MutableClock(Instant now) {
      this.now = now;
    }

    @Override
    public Instant now() {
      return now;
    }

    void advance(Duration duration) {
      now = now.plus(duration);
    }

    void set(Instant instant) {
      now = instant;
    }
  }
}
