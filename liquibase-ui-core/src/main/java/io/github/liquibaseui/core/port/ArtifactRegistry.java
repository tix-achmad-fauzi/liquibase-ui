package io.github.liquibaseui.core.port;

import io.github.liquibaseui.core.domain.project.ArtifactId;
import io.github.liquibaseui.core.error.CoreException;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

public interface ArtifactRegistry {

  RegistrySnapshot scan(Path driverDir, Path extensionDir);

  Optional<ArtifactDescriptor> findById(ArtifactId id);

  ArtifactRuntime acquireRuntime(ArtifactId id) throws CoreException;

  record RegistrySnapshot(List<ArtifactDescriptor> drivers, List<ArtifactDescriptor> extensions) {
  }

  record ArtifactDescriptor(
      ArtifactId id,
      String displayName,
      String version,
      String driverClass,
      Path file,
      boolean valid,
      String warning
  ) {
  }

  interface ArtifactRuntime extends AutoCloseable {

    ClassLoader classLoader();

    @Override
    void close();
  }
}
