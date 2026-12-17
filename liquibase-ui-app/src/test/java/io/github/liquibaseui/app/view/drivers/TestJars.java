package io.github.liquibaseui.app.view.drivers;

import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.jar.Attributes;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;

/** Writes small JAR files into a temp drivers/extensions folder for scan tests. */
final class TestJars {

  private TestJars() {
  }

  /** A JDBC driver JAR: service descriptor naming {@code driverClass}, manifest version. */
  static Path driver(Path directory, String fileName, String driverClass, String version) {
    return jar(directory, fileName, Map.of("Implementation-Version", version),
        Map.of("META-INF/services/java.sql.Driver", "# comment\n" + driverClass + "\n"));
  }

  /** A JAR without a JDBC service descriptor. */
  static Path plain(Path directory, String fileName) {
    return jar(directory, fileName, Map.of(), Map.of("notes.txt", "backup"));
  }

  /** A Liquibase extension JAR; {@code liquibaseVersion} null leaves compatibility unknown. */
  static Path extension(Path directory, String fileName, String liquibaseVersion) {
    Map<String, String> attributes = liquibaseVersion == null
        ? Map.of()
        : Map.of("Liquibase-Core-Version", liquibaseVersion);
    return jar(directory, fileName, attributes, Map.of("ext.txt", "extension"));
  }

  /** A file with a .jar name that is not a ZIP archive. */
  static Path corrupt(Path directory, String fileName) {
    try {
      Files.createDirectories(directory);
      return Files.writeString(directory.resolve(fileName), "not a jar");
    } catch (IOException exception) {
      throw new UncheckedIOException(exception);
    }
  }

  private static Path jar(Path directory, String fileName, Map<String, String> attributes, Map<String, String> entries) {
    Manifest manifest = new Manifest();
    manifest.getMainAttributes().put(Attributes.Name.MANIFEST_VERSION, "1.0");
    attributes.forEach((name, value) -> manifest.getMainAttributes().putValue(name, value));
    try {
      Files.createDirectories(directory);
      Path jar = directory.resolve(fileName);
      try (OutputStream file = Files.newOutputStream(jar); JarOutputStream out = new JarOutputStream(file, manifest)) {
        for (Map.Entry<String, String> entry : entries.entrySet()) {
          out.putNextEntry(new JarEntry(entry.getKey()));
          out.write(entry.getValue().getBytes(StandardCharsets.UTF_8));
          out.closeEntry();
        }
      }
      return jar;
    } catch (IOException exception) {
      throw new UncheckedIOException(exception);
    }
  }
}
