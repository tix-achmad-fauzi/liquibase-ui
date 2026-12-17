package io.github.liquibaseui.app.config;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.time.Duration;
import java.util.EnumSet;
import java.util.Objects;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * {@code liquibase-ui.*} server settings (docs/v7/TECH.md §3.2).
 *
 * <p>Binding fails fast, which stops startup with the message, when a value is invalid. The data
 * directory is created with owner-only permissions where the file system supports POSIX
 * permissions. The workspace root must already exist and is stored as its real path, so later
 * containment checks compare real paths.
 */
@ConfigurationProperties("liquibase-ui")
public record LiquibaseUiProperties(
    Path dataDir,
    Path workspaceRoot,
    @DefaultValue("15m") Duration vaultIdleTimeout,
    @DefaultValue Executor executor,
    @DefaultValue Login login
) {

  static final int MAX_EXECUTOR_THREADS = 64;

  public LiquibaseUiProperties {
    dataDir = prepareDataDir(Objects.requireNonNull(dataDir, "liquibase-ui.data-dir is required"));
    workspaceRoot = realDirectory(
        Objects.requireNonNull(workspaceRoot, "liquibase-ui.workspace-root is required"),
        "liquibase-ui.workspace-root"
    );
    requirePositive(vaultIdleTimeout, "liquibase-ui.vault-idle-timeout");
    Objects.requireNonNull(executor, "liquibase-ui.executor is required");
    Objects.requireNonNull(login, "liquibase-ui.login is required");
  }

  /** Bounded worker pool for JDBC/Liquibase work (TECH §8). */
  public record Executor(@DefaultValue("8") int threads, @DefaultValue("64") int queueCapacity) {

    public Executor {
      if (threads < 1 || threads > MAX_EXECUTOR_THREADS) {
        throw new IllegalArgumentException(
            "liquibase-ui.executor.threads must be between 1 and " + MAX_EXECUTOR_THREADS + " but was " + threads);
      }
      if (queueCapacity < 0) {
        throw new IllegalArgumentException("liquibase-ui.executor.queue-capacity must be >= 0 but was " + queueCapacity);
      }
    }
  }

  /** Failed-login throttling and lockout (TECH §5.4). */
  public record Login(
      @DefaultValue("3") int delayAfterFailures,
      @DefaultValue("60s") Duration maxDelay,
      @DefaultValue("10") int lockAfterFailures,
      @DefaultValue("15m") Duration lastAdminLockDuration
  ) {

    public Login {
      if (delayAfterFailures < 1) {
        throw new IllegalArgumentException("liquibase-ui.login.delay-after-failures must be >= 1");
      }
      if (lockAfterFailures <= delayAfterFailures) {
        throw new IllegalArgumentException(
            "liquibase-ui.login.lock-after-failures must be greater than delay-after-failures");
      }
      requirePositive(maxDelay, "liquibase-ui.login.max-delay");
      requirePositive(lastAdminLockDuration, "liquibase-ui.login.last-admin-lock-duration");
    }
  }

  private static Path prepareDataDir(Path configured) {
    Path dataDir = configured.toAbsolutePath().normalize();
    try {
      if (Files.exists(dataDir, LinkOption.NOFOLLOW_LINKS) && !Files.isDirectory(dataDir)) {
        throw new IllegalArgumentException("liquibase-ui.data-dir is not a directory: " + dataDir);
      }
      Files.createDirectories(dataDir);
      if (FileSystems.getDefault().supportedFileAttributeViews().contains("posix")) {
        Files.setPosixFilePermissions(dataDir, EnumSet.of(
            PosixFilePermission.OWNER_READ,
            PosixFilePermission.OWNER_WRITE,
            PosixFilePermission.OWNER_EXECUTE
        ));
      }
      return dataDir;
    } catch (IOException exception) {
      throw new UncheckedIOException("liquibase-ui.data-dir could not be prepared: " + dataDir, exception);
    }
  }

  private static Path realDirectory(Path configured, String propertyName) {
    Path candidate = configured.toAbsolutePath().normalize();
    if (!Files.isDirectory(candidate)) {
      throw new IllegalArgumentException(propertyName + " must be an existing directory: " + candidate);
    }
    try {
      return candidate.toRealPath();
    } catch (IOException exception) {
      throw new UncheckedIOException(propertyName + " could not be resolved: " + candidate, exception);
    }
  }

  private static void requirePositive(Duration value, String propertyName) {
    Objects.requireNonNull(value, propertyName + " is required");
    if (value.isZero() || value.isNegative()) {
      throw new IllegalArgumentException(propertyName + " must be > 0 but was " + value);
    }
  }
}
