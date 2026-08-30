package io.github.liquibaseui.engine.artifact;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.error.ErrorCode;
import io.github.liquibaseui.core.port.ArtifactRegistry;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.jar.Attributes;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class FileSystemArtifactRegistryTest {

  @TempDir
  Path tempDir;

  @Test
  void scanAndAcquire_whenTwoDriverVersionsPresent_keepsSeparateClassloaders() throws Exception {
    Path driverDir = tempDir.resolve("drivers");
    Files.createDirectories(driverDir);
    createDriverJar(driverDir.resolve("postgresql-1.jar"), "PostgreSQL JDBC Driver", "42.7.2");
    createDriverJar(driverDir.resolve("postgresql-2.jar"), "PostgreSQL JDBC Driver", "42.7.3");

    FileSystemArtifactRegistry registry = new FileSystemArtifactRegistry();
    ArtifactRegistry.RegistrySnapshot snapshot = registry.scan(driverDir, tempDir.resolve("extensions"));

    assertThat(snapshot.drivers()).hasSize(2);
    assertThat(snapshot.drivers()).allMatch(ArtifactRegistry.ArtifactDescriptor::valid);

    var runtimeOne = registry.acquireRuntime(snapshot.drivers().get(0).id());
    var runtimeTwo = registry.acquireRuntime(snapshot.drivers().get(1).id());
    try {
      assertThat(runtimeOne.classLoader()).isNotSameAs(runtimeTwo.classLoader());
    } finally {
      runtimeOne.close();
      runtimeTwo.close();
    }
  }

  @Test
  void scan_whenJarCorrupt_reportsInvalidEntryAndContinues() throws Exception {
    Path driverDir = tempDir.resolve("drivers");
    Files.createDirectories(driverDir);
    Files.writeString(driverDir.resolve("broken.jar"), "not-a-jar", StandardCharsets.UTF_8);

    FileSystemArtifactRegistry registry = new FileSystemArtifactRegistry();
    ArtifactRegistry.RegistrySnapshot snapshot = registry.scan(driverDir, tempDir.resolve("extensions"));

    assertThat(snapshot.drivers()).hasSize(1);
    assertThat(snapshot.drivers().getFirst().valid()).isFalse();
    assertThat(snapshot.drivers().getFirst().warning()).contains("Invalid or corrupt JAR");
  }

  @Test
  void scan_whenExtensionCompatibilityMatches_keepsEntryValid() throws Exception {
    Path extensionDir = tempDir.resolve("extensions");
    Files.createDirectories(extensionDir);
    createExtensionJar(
        extensionDir.resolve("liquibase-mongodb.jar"),
        "Liquibase MongoDB",
        "4.32.0",
        runtimeLiquibaseVersion()
    );

    FileSystemArtifactRegistry registry = new FileSystemArtifactRegistry();
    ArtifactRegistry.RegistrySnapshot snapshot = registry.scan(tempDir.resolve("drivers"), extensionDir);

    assertThat(snapshot.extensions()).hasSize(1);
    assertThat(snapshot.extensions().getFirst().valid()).isTrue();
    assertThat(snapshot.extensions().getFirst().warning()).isNull();
  }

  @Test
  void scan_whenExtensionCompatibilityUnknown_reportsWarningButStaysValid() throws Exception {
    Path extensionDir = tempDir.resolve("extensions");
    Files.createDirectories(extensionDir);
    createExtensionJar(
        extensionDir.resolve("liquibase-mongodb.jar"),
        "Liquibase MongoDB",
        "4.32.0",
        null
    );

    FileSystemArtifactRegistry registry = new FileSystemArtifactRegistry();
    ArtifactRegistry.RegistrySnapshot snapshot = registry.scan(tempDir.resolve("drivers"), extensionDir);

    assertThat(snapshot.extensions()).hasSize(1);
    assertThat(snapshot.extensions().getFirst().valid()).isTrue();
    assertThat(snapshot.extensions().getFirst().warning()).contains("compatibility unknown");
  }

  @Test
  void acquireRuntime_whenExtensionCompatibilityMismatch_throwsExtensionIncompatible() throws Exception {
    Path extensionDir = tempDir.resolve("extensions");
    Files.createDirectories(extensionDir);
    createExtensionJar(
        extensionDir.resolve("liquibase-mongodb.jar"),
        "Liquibase MongoDB",
        "4.32.0",
        "0.0.1"
    );

    FileSystemArtifactRegistry registry = new FileSystemArtifactRegistry();
    ArtifactRegistry.RegistrySnapshot snapshot = registry.scan(tempDir.resolve("drivers"), extensionDir);

    assertThat(snapshot.extensions()).hasSize(1);
    assertThat(snapshot.extensions().getFirst().valid()).isFalse();
    assertThat(snapshot.extensions().getFirst().warning()).contains("compatibility mismatch");

    assertThatThrownBy(() -> registry.acquireRuntime(snapshot.extensions().getFirst().id()))
        .isInstanceOf(CoreException.class)
        .extracting(exception -> ((CoreException) exception).getCode())
        .isEqualTo(ErrorCode.EXTENSION_INCOMPATIBLE);
  }

  private static void createDriverJar(Path jarPath, String title, String version) throws IOException {
    Manifest manifest = new Manifest();
    Attributes attributes = manifest.getMainAttributes();
    attributes.put(Attributes.Name.MANIFEST_VERSION, "1.0");
    attributes.putValue("Implementation-Title", title);
    attributes.putValue("Implementation-Version", version);

    try (JarOutputStream out = new JarOutputStream(Files.newOutputStream(jarPath), manifest)) {
      out.putNextEntry(new JarEntry("META-INF/services/java.sql.Driver"));
      out.write("com.example.DemoDriver\n".getBytes(StandardCharsets.UTF_8));
      out.closeEntry();
    }
  }

  private static void createExtensionJar(
      Path jarPath,
      String title,
      String version,
      String liquibaseCoreVersion
  ) throws IOException {
    Manifest manifest = new Manifest();
    Attributes attributes = manifest.getMainAttributes();
    attributes.put(Attributes.Name.MANIFEST_VERSION, "1.0");
    attributes.putValue("Implementation-Title", title);
    attributes.putValue("Implementation-Version", version);
    if (liquibaseCoreVersion != null) {
      attributes.putValue("Liquibase-Core-Version", liquibaseCoreVersion);
    }

    try (JarOutputStream out = new JarOutputStream(Files.newOutputStream(jarPath), manifest)) {
      out.putNextEntry(new JarEntry("META-INF/README.txt"));
      out.write("extension".getBytes(StandardCharsets.UTF_8));
      out.closeEntry();
    }
  }

  private static String runtimeLiquibaseVersion() {
    String version = liquibase.Liquibase.class.getPackage().getImplementationVersion();
    if (version == null || version.isBlank()) {
      return "4.32.0";
    }
    return version;
  }
}
