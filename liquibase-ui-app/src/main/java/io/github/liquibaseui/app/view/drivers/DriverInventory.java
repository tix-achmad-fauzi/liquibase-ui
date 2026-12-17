package io.github.liquibaseui.app.view.drivers;

import io.github.liquibaseui.app.view.drivers.DriverRow.Kind;
import io.github.liquibaseui.app.view.drivers.DriverRow.Status;
import io.github.liquibaseui.core.port.ArtifactRegistry;
import io.github.liquibaseui.core.port.ArtifactRegistry.ArtifactDescriptor;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Scans the operator-managed {@code drivers/} and {@code extensions/} directories of the data
 * directory through the {@link ArtifactRegistry} and turns the snapshot into grid rows. Scanning
 * reads and hashes every JAR, so callers run it off the UI thread.
 *
 * <p>The registry reports warnings as English text. They are mapped to i18n keys here so raw engine
 * text (which can include exception messages) never reaches the browser.
 */
final class DriverInventory {

  static final String DRIVERS_DIRECTORY = "drivers";
  static final String EXTENSIONS_DIRECTORY = "extensions";

  static final String WARNING_NO_SERVICE_DESCRIPTOR = "drivers.warning.noServiceDescriptor";
  static final String WARNING_EMPTY_SERVICE_DESCRIPTOR = "drivers.warning.emptyServiceDescriptor";
  static final String WARNING_CORRUPT_JAR = "drivers.warning.corruptJar";
  static final String WARNING_EXTENSION_INCOMPATIBLE = "drivers.warning.extensionIncompatible";
  static final String WARNING_EXTENSION_COMPATIBILITY_UNKNOWN = "drivers.warning.extensionCompatibilityUnknown";
  static final String WARNING_OTHER = "drivers.warning.other";

  private static final Comparator<DriverRow> BY_FILE_NAME = Comparator.comparing(DriverRow::fileName);

  private final ArtifactRegistry artifactRegistry;
  private final Path driversDirectory;
  private final Path extensionsDirectory;

  DriverInventory(ArtifactRegistry artifactRegistry, Path dataDirectory) {
    this.artifactRegistry = Objects.requireNonNull(artifactRegistry, "artifactRegistry is required");
    Objects.requireNonNull(dataDirectory, "dataDirectory is required");
    this.driversDirectory = dataDirectory.resolve(DRIVERS_DIRECTORY);
    this.extensionsDirectory = dataDirectory.resolve(EXTENSIONS_DIRECTORY);
  }

  Path driversDirectory() {
    return driversDirectory;
  }

  Path extensionsDirectory() {
    return extensionsDirectory;
  }

  /** Rescans both directories (replacing the registry's snapshot); drivers first, each by name. */
  List<DriverRow> scan() {
    ArtifactRegistry.RegistrySnapshot snapshot = artifactRegistry.scan(driversDirectory, extensionsDirectory);
    List<DriverRow> rows = new ArrayList<>();
    snapshot.drivers().stream().map(descriptor -> toRow(descriptor, Kind.DRIVER)).sorted(BY_FILE_NAME).forEach(rows::add);
    snapshot.extensions().stream().map(descriptor -> toRow(descriptor, Kind.EXTENSION)).sorted(BY_FILE_NAME)
        .forEach(rows::add);
    return List.copyOf(rows);
  }

  static DriverRow toRow(ArtifactDescriptor descriptor, Kind kind) {
    Optional<String> warningKey = Optional.ofNullable(descriptor.warning()).map(DriverInventory::warningKey);
    Status status = !descriptor.valid() ? Status.INVALID : warningKey.isPresent() ? Status.WARNING : Status.LOADED;
    return new DriverRow(
        descriptor.file().getFileName().toString(),
        kind,
        descriptor.id().mavenCoordinates(),
        nonBlank(descriptor.version()),
        nonBlank(descriptor.driverClass()),
        descriptor.id().sha256(),
        status,
        warningKey
    );
  }

  /** Maps the registry's warning text (FileSystemArtifactRegistry) to an i18n key. */
  static String warningKey(String warning) {
    if (warning.startsWith("No JDBC service descriptor")) {
      return WARNING_NO_SERVICE_DESCRIPTOR;
    }
    if (warning.startsWith("JDBC service descriptor is empty")) {
      return WARNING_EMPTY_SERVICE_DESCRIPTOR;
    }
    if (warning.startsWith("Invalid or corrupt JAR")) {
      return WARNING_CORRUPT_JAR;
    }
    if (warning.startsWith("Extension Liquibase compatibility mismatch")) {
      return WARNING_EXTENSION_INCOMPATIBLE;
    }
    if (warning.startsWith("Extension Liquibase compatibility unknown")) {
      return WARNING_EXTENSION_COMPATIBILITY_UNKNOWN;
    }
    return WARNING_OTHER;
  }

  private static Optional<String> nonBlank(String value) {
    return Optional.ofNullable(value).map(String::trim).filter(text -> !text.isEmpty());
  }
}
