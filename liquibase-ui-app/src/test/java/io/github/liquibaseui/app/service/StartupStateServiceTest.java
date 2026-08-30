package io.github.liquibaseui.app.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.liquibaseui.app.navigation.NavigationStructure.Destination;
import io.github.liquibaseui.core.domain.project.ArtifactId;
import io.github.liquibaseui.core.port.ArtifactRegistry;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class StartupStateServiceTest {

  @Test
  void destination_whenNoProjectOpen_defaultsToFirstLaunch() {
    StartupStateService service = new StartupStateService(new InMemoryArtifactRegistry(List.of()), Path.of("."));

    service.setDriversAvailable(true);

    assertEquals(Destination.FIRST_LAUNCH, service.currentDestination());
    assertFalse(service.projectOpenProperty().get());
  }

  @Test
  void destination_whenProjectOpened_routesToOverview() {
    StartupStateService service = new StartupStateService(new InMemoryArtifactRegistry(List.of()), Path.of("."));

    service.markProjectOpened();

    assertEquals(Destination.OVERVIEW, service.currentDestination());
    assertTrue(service.projectOpenProperty().get());
  }

  @Test
  void refreshDrivers_whenDriversExist_marksAvailability() {
    ArtifactRegistry.ArtifactDescriptor descriptor = new ArtifactRegistry.ArtifactDescriptor(
        new ArtifactId("abc", "org.postgresql:postgresql:42.7.3"),
        "postgres",
        "42.7.3",
        "org.postgresql.Driver",
        Path.of("/tmp/postgresql.jar"),
        true,
        null
    );
    StartupStateService service = new StartupStateService(
        new InMemoryArtifactRegistry(List.of(descriptor)),
        Path.of(".")
    );

    service.refreshDrivers();

    assertTrue(service.driversAvailableProperty().get());
  }

  private static final class InMemoryArtifactRegistry implements ArtifactRegistry {

    private final RegistrySnapshot snapshot;

    private InMemoryArtifactRegistry(List<ArtifactDescriptor> drivers) {
      this.snapshot = new RegistrySnapshot(drivers, List.of());
    }

    @Override
    public RegistrySnapshot scan(Path driverDir, Path extensionDir) {
      return snapshot;
    }

    @Override
    public Optional<ArtifactDescriptor> findById(ArtifactId id) {
      return Optional.empty();
    }

    @Override
    public ArtifactRuntime acquireRuntime(ArtifactId id) {
      throw new UnsupportedOperationException("Not required for this test");
    }
  }
}
