package io.github.liquibaseui.app.view.drivers;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.liquibaseui.app.view.drivers.DriverRow.Kind;
import io.github.liquibaseui.app.view.drivers.DriverRow.Status;
import io.github.liquibaseui.core.domain.project.ArtifactId;
import io.github.liquibaseui.core.port.ArtifactRegistry.ArtifactDescriptor;
import io.github.liquibaseui.engine.artifact.FileSystemArtifactRegistry;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class DriverInventoryTest {

  @TempDir
  private Path dataDir;

  @Test
  void scan_listsDriversThenExtensions_eachByFileName_withStatusAndWarningKeys() {
    TestJars.driver(dataDir.resolve("drivers"), "postgresql-42.7.3.jar", "org.postgresql.Driver", "42.7.3");
    TestJars.plain(dataDir.resolve("drivers"), "notes-backup.jar");
    TestJars.corrupt(dataDir.resolve("drivers"), "broken.jar");
    TestJars.extension(dataDir.resolve("extensions"), "liquibase-mongodb.jar", null);
    TestJars.extension(dataDir.resolve("extensions"), "liquibase-legacy.jar", "1.0.0");

    List<DriverRow> rows = new DriverInventory(new FileSystemArtifactRegistry(), dataDir).scan();

    assertThat(rows).extracting(DriverRow::fileName).containsExactly(
        "broken.jar", "notes-backup.jar", "postgresql-42.7.3.jar", "liquibase-legacy.jar", "liquibase-mongodb.jar");
    assertThat(rows).extracting(DriverRow::kind).containsExactly(
        Kind.DRIVER, Kind.DRIVER, Kind.DRIVER, Kind.EXTENSION, Kind.EXTENSION);
    assertThat(rows).extracting(DriverRow::status).containsExactly(
        Status.INVALID, Status.INVALID, Status.LOADED, Status.INVALID, Status.WARNING);
    assertThat(rows).extracting(DriverRow::warningKey).containsExactly(
        Optional.of(DriverInventory.WARNING_CORRUPT_JAR),
        Optional.of(DriverInventory.WARNING_NO_SERVICE_DESCRIPTOR),
        Optional.empty(),
        Optional.of(DriverInventory.WARNING_EXTENSION_INCOMPATIBLE),
        Optional.of(DriverInventory.WARNING_EXTENSION_COMPATIBILITY_UNKNOWN));

    DriverRow postgres = rows.get(2);
    assertThat(postgres.version()).contains("42.7.3");
    assertThat(postgres.detectedClass()).contains("org.postgresql.Driver");
    assertThat(postgres.coordinates()).isEqualTo("local:file:postgresql-42.7.3.jar");
    assertThat(postgres.sha256()).hasSize(64).matches("[0-9a-f]+");
  }

  @Test
  void scan_withMissingDirectories_isEmpty() {
    assertThat(new DriverInventory(new FileSystemArtifactRegistry(), dataDir).scan()).isEmpty();
  }

  @Test
  void directories_areUnderTheDataDirectory() {
    DriverInventory inventory = new DriverInventory(new FileSystemArtifactRegistry(), dataDir);

    assertThat(inventory.driversDirectory()).isEqualTo(dataDir.resolve("drivers"));
    assertThat(inventory.extensionsDirectory()).isEqualTo(dataDir.resolve("extensions"));
  }

  @ParameterizedTest
  @CsvSource(delimiter = '|', textBlock = """
      No JDBC service descriptor found                                  | drivers.warning.noServiceDescriptor
      JDBC service descriptor is empty                                  | drivers.warning.emptyServiceDescriptor
      Invalid or corrupt JAR: /secret/path/x.jar (zip END header)        | drivers.warning.corruptJar
      Extension Liquibase compatibility mismatch: requires 1 but runtime is 4 | drivers.warning.extensionIncompatible
      Extension Liquibase compatibility unknown: missing manifest metadata | drivers.warning.extensionCompatibilityUnknown
      something new                                                     | drivers.warning.other
      """)
  void warningKey_mapsEveryRegistryWarning(String warning, String key) {
    assertThat(DriverInventory.warningKey(warning)).isEqualTo(key);
  }

  @Test
  void toRow_blankVersionAndClassBecomeEmpty_validWithoutWarningIsLoaded() {
    ArtifactDescriptor descriptor = new ArtifactDescriptor(
        new ArtifactId("ab".repeat(32), "local:file:x.jar"), "x", " ", null, Path.of("drivers/x.jar"), true, null);

    DriverRow row = DriverInventory.toRow(descriptor, Kind.DRIVER);

    assertThat(row.version()).isEmpty();
    assertThat(row.detectedClass()).isEmpty();
    assertThat(row.status()).isEqualTo(Status.LOADED);
    assertThat(row.warningKey()).isEmpty();
  }

  @Test
  void missingDrivers_listsDistinctCoordinatesOfConnectionsWithoutAValidLoadedDriver() {
    DriverRow loaded = row("a.jar", "sha-loaded", Status.LOADED);
    DriverRow invalid = row("b.jar", "sha-invalid", Status.INVALID);
    var project = MissingDriversFixtures.projectNeeding(
        new ArtifactId("sha-loaded", "org.postgresql:postgresql:42.7.3"),
        new ArtifactId("sha-invalid", "org.mariadb.jdbc:mariadb-java-client:3.4.0"),
        new ArtifactId("sha-absent", "com.mysql:mysql-connector-j:9.0.0"),
        new ArtifactId("sha-absent", "com.mysql:mysql-connector-j:9.0.0"));

    assertThat(MissingDrivers.coordinates(project, List.of(loaded, invalid))).containsExactly(
        "com.mysql:mysql-connector-j:9.0.0", "org.mariadb.jdbc:mariadb-java-client:3.4.0");
    assertThat(MissingDrivers.coordinates(null, List.of())).isEmpty();
  }

  private static DriverRow row(String fileName, String sha256, Status status) {
    return new DriverRow(fileName, Kind.DRIVER, "local:file:" + fileName, Optional.empty(), Optional.empty(),
        sha256, status, Optional.empty());
  }
}
