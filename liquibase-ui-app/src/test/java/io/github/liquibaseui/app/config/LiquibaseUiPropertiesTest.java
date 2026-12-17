package io.github.liquibaseui.app.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LiquibaseUiPropertiesTest {

  private static final LiquibaseUiProperties.Executor EXECUTOR = new LiquibaseUiProperties.Executor(8, 64);
  private static final LiquibaseUiProperties.Login LOGIN =
      new LiquibaseUiProperties.Login(3, Duration.ofSeconds(60), 10, Duration.ofMinutes(15));

  @TempDir
  Path tempDir;

  @Test
  void constructor_whenDataDirMissing_createsItOwnerOnly() throws IOException {
    Path dataDir = tempDir.resolve("data/nested");
    Path workspace = Files.createDirectory(tempDir.resolve("ws"));

    LiquibaseUiProperties properties = properties(dataDir, workspace);

    assertTrue(Files.isDirectory(properties.dataDir()));
    assertTrue(properties.dataDir().isAbsolute());
    assumeTrue(FileSystems.getDefault().supportedFileAttributeViews().contains("posix"));
    assertEquals("rwx------", PosixFilePermissions.toString(Files.getPosixFilePermissions(properties.dataDir())));
  }

  @Test
  void constructor_whenWorkspaceRootMissing_failsFast() {
    IllegalArgumentException failure = assertThrows(
        IllegalArgumentException.class,
        () -> properties(tempDir.resolve("data"), tempDir.resolve("missing"))
    );

    assertTrue(failure.getMessage().contains("liquibase-ui.workspace-root"));
  }

  @Test
  void constructor_whenWorkspaceRootIsFile_failsFast() throws IOException {
    Path file = Files.createFile(tempDir.resolve("file.txt"));

    assertThrows(IllegalArgumentException.class, () -> properties(tempDir.resolve("data"), file));
  }

  @Test
  void constructor_whenDataDirIsFile_failsFast() throws IOException {
    Path file = Files.createFile(tempDir.resolve("data-file"));
    Path workspace = Files.createDirectory(tempDir.resolve("ws"));

    assertThrows(IllegalArgumentException.class, () -> properties(file, workspace));
  }

  @Test
  void constructor_whenWorkspaceRootIsSymlink_storesRealPath() throws IOException {
    Path realWorkspace = Files.createDirectory(tempDir.resolve("real-ws"));
    Path link = Files.createSymbolicLink(tempDir.resolve("link-ws"), realWorkspace);

    LiquibaseUiProperties properties = properties(tempDir.resolve("data"), link);

    assertEquals(realWorkspace.toRealPath(), properties.workspaceRoot());
  }

  @Test
  void constructor_whenDurationsNotPositive_failsFast() throws IOException {
    Path workspace = Files.createDirectory(tempDir.resolve("ws"));

    assertThrows(IllegalArgumentException.class, () ->
        new LiquibaseUiProperties(tempDir.resolve("data"), workspace, Duration.ZERO, EXECUTOR, LOGIN));
    assertThrows(IllegalArgumentException.class, () ->
        new LiquibaseUiProperties.Login(3, Duration.ofSeconds(-1), 10, Duration.ofMinutes(15)));
    assertThrows(IllegalArgumentException.class, () ->
        new LiquibaseUiProperties.Login(3, Duration.ofSeconds(60), 10, Duration.ZERO));
  }

  @Test
  void executor_whenOutOfRange_failsFast() {
    assertThrows(IllegalArgumentException.class, () -> new LiquibaseUiProperties.Executor(0, 64));
    assertThrows(IllegalArgumentException.class, () -> new LiquibaseUiProperties.Executor(65, 64));
    assertThrows(IllegalArgumentException.class, () -> new LiquibaseUiProperties.Executor(8, -1));
  }

  @Test
  void login_whenLockNotAfterDelay_failsFast() {
    assertThrows(IllegalArgumentException.class, () ->
        new LiquibaseUiProperties.Login(0, Duration.ofSeconds(60), 10, Duration.ofMinutes(15)));
    assertThrows(IllegalArgumentException.class, () ->
        new LiquibaseUiProperties.Login(3, Duration.ofSeconds(60), 3, Duration.ofMinutes(15)));
  }

  private static LiquibaseUiProperties properties(Path dataDir, Path workspace) {
    return new LiquibaseUiProperties(dataDir, workspace, Duration.ofMinutes(15), EXECUTOR, LOGIN);
  }
}
