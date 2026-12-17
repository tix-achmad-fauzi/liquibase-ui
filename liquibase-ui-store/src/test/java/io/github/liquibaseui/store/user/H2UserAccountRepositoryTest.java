package io.github.liquibaseui.store.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assumptions.assumeThat;

import io.github.liquibaseui.core.domain.user.Role;
import io.github.liquibaseui.core.domain.user.UserAccount;
import io.github.liquibaseui.core.domain.user.UserId;
import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.error.ErrorCode;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class H2UserAccountRepositoryTest {

  private static final String PLAINTEXT = "operator-password-1";
  private static final Instant NOW = Instant.parse("2026-12-09T10:15:30.123456789Z");

  @TempDir
  Path tempDir;

  private Path databaseFile;
  private H2UserAccountRepository repository;

  @BeforeEach
  void setUp() {
    databaseFile = tempDir.resolve("users.mv.db");
    repository = new H2UserAccountRepository(databaseFile);
  }

  @Test
  void insertAndFind_roundTripsAccount() {
    UserAccount account = UserAccount.create("alice", "$argon2id$hash", Role.ADMIN);

    repository.insert(account);

    assertThat(repository.count()).isEqualTo(1);
    assertThat(repository.findById(account.id())).contains(account);
    assertThat(repository.findByUsername("alice")).contains(account);
    assertThat(repository.findByUsername("bob")).isEmpty();
    assertThat(repository.findById(UserId.random())).isEmpty();
  }

  @Test
  void rawRow_storesOnlyArgon2idHashNeverPlaintext() throws Exception {
    String hash = new Argon2PasswordHasher().hash(PLAINTEXT.toCharArray());
    repository.insert(UserAccount.create("bob", hash, Role.OPERATOR));

    try (Connection connection = DriverManager.getConnection("jdbc:h2:file:" + tempDir.resolve("users"));
         Statement statement = connection.createStatement();
         ResultSet row = statement.executeQuery("SELECT * FROM user_account WHERE username = 'bob'")) {
      row.next();
      String storedHash = row.getString("password_hash");
      assertThat(storedHash).startsWith("$argon2id$").isNotEqualTo(PLAINTEXT).doesNotContain(PLAINTEXT);
      for (int column = 1; column <= row.getMetaData().getColumnCount(); column++) {
        assertThat(String.valueOf(row.getObject(column))).doesNotContain(PLAINTEXT);
      }
    }
    assertThat(Files.readAllBytes(databaseFile)).asString().doesNotContain(PLAINTEXT);
  }

  @Test
  void insert_whenUsernameExists_failsWithUsernameTaken() {
    repository.insert(UserAccount.create("alice", "$argon2id$a", Role.ADMIN));

    assertThatThrownBy(() -> repository.insert(UserAccount.create("alice", "$argon2id$b", Role.OPERATOR)))
        .isInstanceOf(CoreException.class)
        .extracting(failure -> ((CoreException) failure).getCode())
        .isEqualTo(ErrorCode.USERNAME_TAKEN);
    assertThat(repository.count()).isEqualTo(1);
  }

  @Test
  void update_persistsAllFieldsIncludingTimedLock() {
    UserAccount account = UserAccount.create("alice", "$argon2id$a", Role.OPERATOR);
    repository.insert(account);
    UserAccount changed = account
        .withRole(Role.ADMIN)
        .withEnabled(false)
        .withThemeId(UserAccount.THEME_DARK)
        .withPasswordHash("$argon2id$b")
        .withLoginFailures(10, NOW, NOW.plusSeconds(900));

    repository.update(changed);

    assertThat(repository.findById(account.id())).contains(changed);
  }

  @Test
  void update_persistsAdminUnlockRequiredLock() {
    UserAccount account = UserAccount.create("alice", "$argon2id$a", Role.OPERATOR);
    repository.insert(account);

    repository.update(account.withLoginFailures(10, NOW, UserAccount.LOCKED_UNTIL_ADMIN_UNLOCK));

    UserAccount stored = repository.findById(account.id()).orElseThrow();
    assertThat(stored.requiresAdminUnlock()).isTrue();
    assertThat(stored.lockedUntil()).isEqualTo(Instant.MAX);

    repository.update(stored.withLoginStateCleared());

    assertThat(repository.findById(account.id()).orElseThrow().lockedUntil()).isNull();
  }

  @Test
  void update_whenUserMissing_failsWithUserNotFound() {
    assertThatThrownBy(() -> repository.update(UserAccount.create("ghost", "$argon2id$a", Role.OPERATOR)))
        .isInstanceOf(CoreException.class)
        .extracting(failure -> ((CoreException) failure).getCode())
        .isEqualTo(ErrorCode.USER_NOT_FOUND);
  }

  @Test
  void update_whenRenamingToExistingUsername_failsWithUsernameTaken() {
    UserAccount alice = UserAccount.create("alice", "$argon2id$a", Role.ADMIN);
    UserAccount bob = UserAccount.create("bob", "$argon2id$b", Role.OPERATOR);
    repository.insert(alice);
    repository.insert(bob);
    UserAccount renamed = new UserAccount(bob.id(), "alice", bob.passwordHash(), bob.role(), true, "light", 0, null, null);

    assertThatThrownBy(() -> repository.update(renamed))
        .isInstanceOf(CoreException.class)
        .extracting(failure -> ((CoreException) failure).getCode())
        .isEqualTo(ErrorCode.USERNAME_TAKEN);
  }

  @Test
  void findAll_ordersByUsername() {
    repository.insert(UserAccount.create("carol", "$argon2id$c", Role.OPERATOR));
    repository.insert(UserAccount.create("alice", "$argon2id$a", Role.ADMIN));
    repository.insert(UserAccount.create("bob", "$argon2id$b", Role.OPERATOR));

    assertThat(repository.findAll()).extracting(UserAccount::username).containsExactly("alice", "bob", "carol");
  }

  @Test
  void insertFirstAdmin_whenAnyUserExists_failsWithSetupAlreadyCompleted() {
    repository.insertFirstAdmin(UserAccount.create("alice", "$argon2id$a", Role.ADMIN));

    assertThatThrownBy(() -> repository.insertFirstAdmin(UserAccount.create("mallory", "$argon2id$m", Role.ADMIN)))
        .isInstanceOf(CoreException.class)
        .extracting(failure -> ((CoreException) failure).getCode())
        .isEqualTo(ErrorCode.SETUP_ALREADY_COMPLETED);
    assertThat(repository.findAll()).extracting(UserAccount::username).containsExactly("alice");
  }

  @Test
  void insertFirstAdmin_whenUsersInsertedOtherwise_stillRefuses() {
    repository.insert(UserAccount.create("bob", "$argon2id$b", Role.OPERATOR));

    assertThatThrownBy(() -> repository.insertFirstAdmin(UserAccount.create("mallory", "$argon2id$m", Role.ADMIN)))
        .isInstanceOf(CoreException.class)
        .extracting(failure -> ((CoreException) failure).getCode())
        .isEqualTo(ErrorCode.SETUP_ALREADY_COMPLETED);
    assertThat(repository.count()).isEqualTo(1);
  }

  @Test
  void insertFirstAdmin_whenCalledConcurrently_createsExactlyOneAdmin() throws Exception {
    int contenders = 8;
    ExecutorService pool = Executors.newFixedThreadPool(contenders);
    CountDownLatch start = new CountDownLatch(1);
    List<Future<Boolean>> results = new ArrayList<>();
    try {
      for (int index = 0; index < contenders; index++) {
        UserAccount candidate = UserAccount.create("admin" + index, "$argon2id$" + index, Role.ADMIN);
        results.add(pool.submit(() -> {
          start.await();
          try {
            repository.insertFirstAdmin(candidate);
            return true;
          } catch (CoreException exception) {
            assertThat(exception.getCode()).isEqualTo(ErrorCode.SETUP_ALREADY_COMPLETED);
            return false;
          }
        }));
      }
      start.countDown();
      long winners = 0;
      for (Future<Boolean> result : results) {
        if (result.get(30, TimeUnit.SECONDS)) {
          winners++;
        }
      }
      assertThat(winners).isEqualTo(1);
      assertThat(repository.count()).isEqualTo(1);
    } finally {
      pool.shutdownNow();
    }
  }

  @Test
  void reopen_keepsUsersInFile() {
    UserAccount account = UserAccount.create("alice", "$argon2id$a", Role.ADMIN);
    repository.insert(account);

    H2UserAccountRepository reopened = new H2UserAccountRepository(databaseFile);

    assertThat(reopened.findByUsername("alice")).contains(account);
  }

  @Test
  void constructor_createsParentDirectoryAndOwnerOnlyDatabaseFile() throws Exception {
    Path nested = tempDir.resolve("nested/data/users.mv.db");

    new H2UserAccountRepository(nested);

    assertThat(nested).exists();
    assumeThat(FileSystems.getDefault().supportedFileAttributeViews()).contains("posix");
    assertThat(PosixFilePermissions.toString(Files.getPosixFilePermissions(nested))).isEqualTo("rw-------");
  }
}
