package io.github.liquibaseui.app;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.springframework.test.context.DynamicPropertyRegistry;

/** Fresh data directory and workspace root for one {@code @SpringBootTest} class. */
public record TestServerDirectories(Path dataDir, Path workspaceRoot) {

  public static TestServerDirectories create(String prefix) {
    return new TestServerDirectories(tempDirectory(prefix + "-data"), tempDirectory(prefix + "-ws"));
  }

  public void register(DynamicPropertyRegistry registry) {
    registry.add("liquibase-ui.data-dir", dataDir::toString);
    registry.add("liquibase-ui.workspace-root", workspaceRoot::toString);
  }

  private static Path tempDirectory(String prefix) {
    try {
      Path directory = Files.createTempDirectory(prefix);
      directory.toFile().deleteOnExit();
      return directory;
    } catch (IOException exception) {
      throw new UncheckedIOException(exception);
    }
  }
}
