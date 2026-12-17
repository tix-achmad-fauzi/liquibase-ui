package io.github.liquibaseui.app.service;

import io.github.liquibaseui.core.port.ArtifactRegistry;
import java.nio.file.Path;
import java.util.Objects;
import org.springframework.stereotype.Component;

/**
 * Server-wide driver scan state. Routing to First launch when no project is open is handled per
 * session (v7: {@code ProjectRequiredGuard}), not here.
 */
@Component
public class StartupStateService {

  private final ArtifactRegistry artifactRegistry;
  private final Path appHomeDirectory;
  private volatile boolean driversAvailable;

  public StartupStateService(ArtifactRegistry artifactRegistry, Path appHomeDirectory) {
    this.artifactRegistry = Objects.requireNonNull(artifactRegistry, "artifactRegistry is required");
    this.appHomeDirectory = Objects.requireNonNull(appHomeDirectory, "appHomeDirectory is required");
  }

  /** Scans the drivers and extensions directories; true when at least one driver is present. */
  public boolean scanDrivers() {
    ArtifactRegistry.RegistrySnapshot snapshot = artifactRegistry.scan(
        appHomeDirectory.resolve("drivers"),
        appHomeDirectory.resolve("extensions")
    );
    return !snapshot.drivers().isEmpty();
  }

  public void refreshDrivers() {
    driversAvailable = scanDrivers();
  }

  public boolean hasDriversAvailable() {
    return driversAvailable;
  }
}
