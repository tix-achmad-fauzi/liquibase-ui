package io.github.liquibaseui.store.user;

import io.github.liquibaseui.core.domain.user.Role;
import io.github.liquibaseui.core.domain.user.UserAccount;
import io.github.liquibaseui.core.domain.user.UserId;
import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.error.ErrorCode;
import io.github.liquibaseui.core.port.UserAccountRepository;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * Local users in an embedded H2 file ({@code <data-dir>/users.mv.db}), plain JDBC.
 *
 * <ul>
 *   <li>No {@code AUTO_SERVER}: only this server process opens the file, so no TCP port is exposed
 *       for the database that holds password hashes.</li>
 *   <li>Owner-only file permissions where the file system supports POSIX permissions.</li>
 *   <li>Usernames are unique (stored lower-case, enforced by a constraint).</li>
 *   <li>{@link #insertFirstAdmin} is atomic: in one transaction it claims a single-row
 *       {@code first_admin_guard} key and checks that the user table is empty, so concurrent first
 *       setups create exactly one ADMIN.</li>
 *   <li>"Locked until an ADMIN unlocks" ({@link UserAccount#LOCKED_UNTIL_ADMIN_UNLOCK}) is stored as
 *       the {@code admin_unlock_required} flag because {@code Instant.MAX} is not a SQL timestamp.</li>
 * </ul>
 */
public class H2UserAccountRepository implements UserAccountRepository {

  static final String UNIQUE_VIOLATION_SQL_STATE = "23505";
  private static final String COLUMNS = """
      id, username, password_hash, role, enabled, theme_id, failed_login_count,
      last_failed_login_at, locked_until, admin_unlock_required""";

  private final Path databaseFile;
  private final String jdbcUrl;

  public H2UserAccountRepository(Path databaseFile) {
    this.databaseFile = Objects.requireNonNull(databaseFile, "databaseFile is required").toAbsolutePath().normalize();
    this.jdbcUrl = "jdbc:h2:file:" + basePath(this.databaseFile);
    createParentDirectory();
    initializeSchema();
    restrictPermissions();
  }

  @Override
  public long count() {
    try (Connection connection = connect();
         Statement statement = connection.createStatement();
         ResultSet resultSet = statement.executeQuery("SELECT COUNT(*) FROM user_account")) {
      resultSet.next();
      return resultSet.getLong(1);
    } catch (SQLException exception) {
      throw failure("count users", exception);
    }
  }

  @Override
  public Optional<UserAccount> findById(UserId id) {
    Objects.requireNonNull(id, "id is required");
    return findOne("SELECT " + COLUMNS + " FROM user_account WHERE id = ?", id.value().toString());
  }

  @Override
  public Optional<UserAccount> findByUsername(String normalizedUsername) {
    Objects.requireNonNull(normalizedUsername, "normalizedUsername is required");
    return findOne("SELECT " + COLUMNS + " FROM user_account WHERE username = ?", normalizedUsername);
  }

  @Override
  public List<UserAccount> findAll() {
    try (Connection connection = connect();
         Statement statement = connection.createStatement();
         ResultSet resultSet = statement.executeQuery("SELECT " + COLUMNS + " FROM user_account ORDER BY username")) {
      List<UserAccount> accounts = new ArrayList<>();
      while (resultSet.next()) {
        accounts.add(map(resultSet));
      }
      return List.copyOf(accounts);
    } catch (SQLException exception) {
      throw failure("list users", exception);
    }
  }

  @Override
  public void insert(UserAccount account) {
    Objects.requireNonNull(account, "account is required");
    try (Connection connection = connect()) {
      insert(connection, account);
    } catch (SQLException exception) {
      throw translateInsertFailure(account, exception);
    }
  }

  @Override
  public void update(UserAccount account) {
    Objects.requireNonNull(account, "account is required");
    String sql = """
        UPDATE user_account SET username = ?, password_hash = ?, role = ?, enabled = ?, theme_id = ?,
          failed_login_count = ?, last_failed_login_at = ?, locked_until = ?, admin_unlock_required = ?
        WHERE id = ?""";
    try (Connection connection = connect();
         PreparedStatement statement = connection.prepareStatement(sql)) {
      statement.setString(1, account.username());
      statement.setString(2, account.passwordHash());
      statement.setString(3, account.role().name());
      statement.setBoolean(4, account.enabled());
      statement.setString(5, account.themeId());
      statement.setInt(6, account.failedLoginCount());
      statement.setObject(7, timestamp(account.lastFailedLoginAt()));
      statement.setObject(8, account.requiresAdminUnlock() ? null : timestamp(account.lockedUntil()));
      statement.setBoolean(9, account.requiresAdminUnlock());
      statement.setString(10, account.id().value().toString());
      if (statement.executeUpdate() == 0) {
        throw new CoreException(ErrorCode.USER_NOT_FOUND, "User not found: " + account.id().value());
      }
    } catch (SQLException exception) {
      throw translateInsertFailure(account, exception);
    }
  }

  @Override
  public void insertFirstAdmin(UserAccount account) {
    Objects.requireNonNull(account, "account is required");
    try (Connection connection = connect()) {
      connection.setAutoCommit(false);
      try {
        try (Statement statement = connection.createStatement()) {
          statement.executeUpdate("INSERT INTO first_admin_guard (id) VALUES (1)");
        }
        try (Statement statement = connection.createStatement();
             ResultSet resultSet = statement.executeQuery("SELECT COUNT(*) FROM user_account")) {
          resultSet.next();
          if (resultSet.getLong(1) > 0) {
            throw setupAlreadyCompleted();
          }
        }
        insert(connection, account);
        connection.commit();
      } catch (SQLException | RuntimeException exception) {
        connection.rollback();
        throw exception;
      }
    } catch (SQLException exception) {
      if (UNIQUE_VIOLATION_SQL_STATE.equals(exception.getSQLState())) {
        throw setupAlreadyCompleted();
      }
      throw failure("create first ADMIN", exception);
    }
  }

  private Optional<UserAccount> findOne(String sql, String parameter) {
    try (Connection connection = connect();
         PreparedStatement statement = connection.prepareStatement(sql)) {
      statement.setString(1, parameter);
      try (ResultSet resultSet = statement.executeQuery()) {
        return resultSet.next() ? Optional.of(map(resultSet)) : Optional.empty();
      }
    } catch (SQLException exception) {
      throw failure("read user", exception);
    }
  }

  private static void insert(Connection connection, UserAccount account) throws SQLException {
    String sql = "INSERT INTO user_account (" + COLUMNS + ") VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
    try (PreparedStatement statement = connection.prepareStatement(sql)) {
      statement.setString(1, account.id().value().toString());
      statement.setString(2, account.username());
      statement.setString(3, account.passwordHash());
      statement.setString(4, account.role().name());
      statement.setBoolean(5, account.enabled());
      statement.setString(6, account.themeId());
      statement.setInt(7, account.failedLoginCount());
      statement.setObject(8, timestamp(account.lastFailedLoginAt()));
      statement.setObject(9, account.requiresAdminUnlock() ? null : timestamp(account.lockedUntil()));
      statement.setBoolean(10, account.requiresAdminUnlock());
      statement.executeUpdate();
    }
  }

  private static UserAccount map(ResultSet resultSet) throws SQLException {
    Instant lockedUntil = resultSet.getBoolean("admin_unlock_required")
        ? UserAccount.LOCKED_UNTIL_ADMIN_UNLOCK
        : instant(resultSet.getObject("locked_until", OffsetDateTime.class));
    return new UserAccount(
        new UserId(UUID.fromString(resultSet.getString("id"))),
        resultSet.getString("username"),
        resultSet.getString("password_hash"),
        Role.valueOf(resultSet.getString("role")),
        resultSet.getBoolean("enabled"),
        resultSet.getString("theme_id"),
        resultSet.getInt("failed_login_count"),
        instant(resultSet.getObject("last_failed_login_at", OffsetDateTime.class)),
        lockedUntil
    );
  }

  private void initializeSchema() {
    try (Connection connection = connect();
         Statement statement = connection.createStatement()) {
      statement.execute("""
          CREATE TABLE IF NOT EXISTS user_account (
            id VARCHAR(36) PRIMARY KEY,
            username VARCHAR(32) NOT NULL,
            password_hash VARCHAR(512) NOT NULL,
            role VARCHAR(16) NOT NULL,
            enabled BOOLEAN NOT NULL,
            theme_id VARCHAR(16) NOT NULL,
            failed_login_count INT NOT NULL,
            last_failed_login_at TIMESTAMP(9) WITH TIME ZONE,
            locked_until TIMESTAMP(9) WITH TIME ZONE,
            admin_unlock_required BOOLEAN NOT NULL,
            CONSTRAINT uq_user_account_username UNIQUE (username),
            CONSTRAINT ck_user_account_username_lower CHECK (username = LOWER(username)),
            CONSTRAINT ck_user_account_role CHECK (role IN ('ADMIN', 'OPERATOR'))
          )""");
      statement.execute("CREATE TABLE IF NOT EXISTS first_admin_guard (id INT PRIMARY KEY CHECK (id = 1))");
    } catch (SQLException exception) {
      throw failure("initialize user store", exception);
    }
  }

  private Connection connect() throws SQLException {
    return DriverManager.getConnection(jdbcUrl);
  }

  private void createParentDirectory() {
    try {
      Files.createDirectories(databaseFile.getParent());
    } catch (IOException exception) {
      throw new UncheckedIOException("Failed to create user store directory", exception);
    }
  }

  /** Applies owner-only permissions to every H2 file of this database (data, trace, lock). */
  private void restrictPermissions() {
    if (!FileSystems.getDefault().supportedFileAttributeViews().contains("posix")) {
      return;
    }
    String baseName = databaseFile.getFileName().toString().replaceFirst("\\.mv\\.db$", "");
    try (Stream<Path> files = Files.list(databaseFile.getParent())) {
      for (Path file : files.filter(path -> path.getFileName().toString().startsWith(baseName + ".")).toList()) {
        Files.setPosixFilePermissions(file, EnumSet.of(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE));
      }
    } catch (IOException exception) {
      throw new UncheckedIOException("Failed to restrict user store permissions", exception);
    }
  }

  private static RuntimeException translateInsertFailure(UserAccount account, SQLException exception) {
    if (UNIQUE_VIOLATION_SQL_STATE.equals(exception.getSQLState())) {
      return new CoreException(ErrorCode.USERNAME_TAKEN, "Username already exists: " + account.username(), exception);
    }
    return failure("save user", exception);
  }

  private static CoreException setupAlreadyCompleted() {
    return new CoreException(ErrorCode.SETUP_ALREADY_COMPLETED, "Initial ADMIN already exists");
  }

  private static IllegalStateException failure(String action, SQLException exception) {
    return new IllegalStateException("Failed to " + action, exception);
  }

  private static OffsetDateTime timestamp(Instant instant) {
    return instant == null ? null : instant.atOffset(ZoneOffset.UTC);
  }

  private static Instant instant(OffsetDateTime value) {
    return value == null ? null : value.toInstant();
  }

  private static String basePath(Path file) {
    String absolute = file.toString();
    return absolute.endsWith(".mv.db") ? absolute.substring(0, absolute.length() - ".mv.db".length()) : absolute;
  }
}
