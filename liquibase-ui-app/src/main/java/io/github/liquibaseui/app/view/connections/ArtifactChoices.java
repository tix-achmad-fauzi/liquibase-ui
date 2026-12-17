package io.github.liquibaseui.app.view.connections;

import io.github.liquibaseui.core.domain.project.ArtifactId;
import io.github.liquibaseui.core.port.ArtifactRegistry;
import io.github.liquibaseui.core.port.ArtifactRegistry.ArtifactDescriptor;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * The JARs a connection can reference, from a scan of the operator-managed {@code drivers/} and
 * {@code extensions/} folders. JDBC connections pick a valid driver; MongoDB connections pick their
 * driver JAR from either folder, a valid extension, and optional additional JARs by SHA-256.
 */
record ArtifactChoices(List<ArtifactDescriptor> drivers, List<ArtifactDescriptor> extensions) {

  static final ArtifactChoices NONE = new ArtifactChoices(List.of(), List.of());

  ArtifactChoices {
    drivers = List.copyOf(drivers);
    extensions = List.copyOf(extensions);
  }

  /** Rescans the folders under {@code dataDirectory} (hashes every JAR: off the UI thread). */
  static ArtifactChoices scan(ArtifactRegistry registry, Path dataDirectory) {
    ArtifactRegistry.RegistrySnapshot snapshot = registry.scan(
        dataDirectory.resolve("drivers"), dataDirectory.resolve("extensions"));
    return new ArtifactChoices(snapshot.drivers(), snapshot.extensions());
  }

  /** Valid JDBC drivers. */
  List<ArtifactId> jdbcDrivers() {
    return drivers.stream().filter(ArtifactDescriptor::valid).map(ArtifactDescriptor::id).toList();
  }

  /** Every scanned JAR: a MongoDB driver has no JDBC descriptor, so validity is not required. */
  List<ArtifactId> anyJar() {
    return all().map(ArtifactDescriptor::id).toList();
  }

  /** SHA-256 of valid extension JARs. */
  List<String> extensionShas() {
    return extensions.stream().filter(ArtifactDescriptor::valid).map(descriptor -> descriptor.id().sha256()).toList();
  }

  /** SHA-256 of every scanned JAR. */
  List<String> anyJarShas() {
    return all().map(descriptor -> descriptor.id().sha256()).toList();
  }

  /** The JAR's file name when it was found by the scan. */
  Optional<String> fileName(ArtifactId id) {
    Objects.requireNonNull(id, "id is required");
    return all().filter(descriptor -> descriptor.id().equals(id)).findFirst().map(ArtifactChoices::fileNameOf);
  }

  /** The file name of the JAR with this SHA-256, when it was found by the scan. */
  Optional<String> fileNameBySha(String sha256) {
    return all().filter(descriptor -> descriptor.id().sha256().equals(sha256)).findFirst()
        .map(ArtifactChoices::fileNameOf);
  }

  /** {@code items} plus {@code current} when the scan no longer has it (shown as missing). */
  static <T> List<T> including(List<T> items, T current) {
    if (current == null || items.contains(current)) {
      return items;
    }
    List<T> result = new ArrayList<>(items);
    result.add(current);
    return result;
  }

  private Stream<ArtifactDescriptor> all() {
    return Stream.concat(drivers.stream(), extensions.stream());
  }

  private static String fileNameOf(ArtifactDescriptor descriptor) {
    return descriptor.file().getFileName().toString();
  }
}
