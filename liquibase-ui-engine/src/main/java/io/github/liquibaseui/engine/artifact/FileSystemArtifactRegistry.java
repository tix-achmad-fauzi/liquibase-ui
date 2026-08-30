package io.github.liquibaseui.engine.artifact;

import io.github.liquibaseui.core.domain.project.ArtifactId;
import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.error.ErrorCode;
import io.github.liquibaseui.core.port.ArtifactRegistry;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.MalformedURLException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.jar.Attributes;
import java.util.jar.JarFile;
import java.util.jar.Manifest;
import liquibase.Liquibase;

public class FileSystemArtifactRegistry implements ArtifactRegistry {

  private static final String PINNED_LIQUIBASE_VERSION = "4.32.0";
  private static final String COMPATIBILITY_MISMATCH_PREFIX = "Extension Liquibase compatibility mismatch:";
  private static final String COMPATIBILITY_UNKNOWN_PREFIX = "Extension Liquibase compatibility unknown:";

  private volatile RegistrySnapshot currentSnapshot = new RegistrySnapshot(List.of(), List.of());
  private final Map<ArtifactId, RuntimeEntry> runtimes = new ConcurrentHashMap<>();

  @Override
  public synchronized RegistrySnapshot scan(Path driverDir, Path extensionDir) {
    List<ArtifactDescriptor> drivers = scanDirectory(driverDir, true);
    List<ArtifactDescriptor> extensions = scanDirectory(extensionDir, false);
    this.currentSnapshot = new RegistrySnapshot(List.copyOf(drivers), List.copyOf(extensions));
    return this.currentSnapshot;
  }

  @Override
  public Optional<ArtifactDescriptor> findById(ArtifactId id) {
    Objects.requireNonNull(id, "artifact id is required");
    return allDescriptors().stream()
        .filter(descriptor -> descriptor.id().equals(id))
        .findFirst();
  }

  @Override
  public ArtifactRuntime acquireRuntime(ArtifactId id) {
    ArtifactDescriptor descriptor = findById(id).orElseThrow(
        () -> new CoreException(ErrorCode.DRIVER_MISSING, "Driver artifact is missing: " + id.sha256())
    );
    if (!descriptor.valid()) {
      throw new CoreException(resolveErrorCode(descriptor), descriptor.warning());
    }

    RuntimeEntry entry = runtimes.computeIfAbsent(id, ignored -> new RuntimeEntry(createClassLoader(descriptor.file())));
    entry.references.incrementAndGet();
    return new ArtifactRuntimeHandle(id, entry);
  }

  private List<ArtifactDescriptor> allDescriptors() {
    List<ArtifactDescriptor> combined = new ArrayList<>(currentSnapshot.drivers());
    combined.addAll(currentSnapshot.extensions());
    return combined;
  }

  private List<ArtifactDescriptor> scanDirectory(Path dir, boolean jdbcDriverDirectory) {
    if (dir == null || !Files.exists(dir)) {
      return List.of();
    }

    try (var stream = Files.list(dir)) {
      return stream
          .filter(path -> path.getFileName().toString().endsWith(".jar"))
          .map(path -> inspectJar(path, jdbcDriverDirectory))
          .toList();
    } catch (IOException exception) {
      throw new IllegalStateException("Failed to scan directory: " + dir, exception);
    }
  }

  private ArtifactDescriptor inspectJar(Path jarPath, boolean jdbcDriverDirectory) {
    try {
      String sha256 = sha256(jarPath);
      String coordinates = "local:file:" + jarPath.getFileName();
      String version = null;
      String title = jarPath.getFileName().toString();
      String driverClass = null;
      String warning = null;
      boolean valid = true;

      try (JarFile jarFile = new JarFile(jarPath.toFile())) {
        Manifest manifest = jarFile.getManifest();
        if (manifest != null) {
          Attributes attributes = manifest.getMainAttributes();
          title = Optional.ofNullable(attributes.getValue("Implementation-Title")).orElse(title);
          version = Optional.ofNullable(attributes.getValue("Implementation-Version")).orElse(null);
        }

        if (jdbcDriverDirectory) {
          var serviceEntry = jarFile.getEntry("META-INF/services/java.sql.Driver");
          if (serviceEntry == null) {
            valid = false;
            warning = "No JDBC service descriptor found";
          } else {
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                jarFile.getInputStream(serviceEntry), StandardCharsets.UTF_8))) {
              driverClass = reader.lines()
                  .map(String::trim)
                  .filter(line -> !line.isEmpty() && !line.startsWith("#"))
                  .findFirst()
                  .orElse(null);
            }
            if (driverClass == null) {
              valid = false;
              warning = "JDBC service descriptor is empty";
            }
          }
        } else {
          ExtensionCompatibility compatibility = evaluateExtensionCompatibility(manifest);
          if (compatibility.status() == CompatibilityStatus.INCOMPATIBLE) {
            valid = false;
            warning = compatibility.message();
          } else if (compatibility.status() == CompatibilityStatus.UNKNOWN) {
            warning = compatibility.message();
          }
        }
      }

      return new ArtifactDescriptor(
          new ArtifactId(sha256, coordinates),
          title,
          version,
          driverClass,
          jarPath,
          valid,
          warning
      );
    } catch (Exception exception) {
      String sha256 = safeSha256(jarPath);
      return new ArtifactDescriptor(
          new ArtifactId(sha256, "local:file:" + jarPath.getFileName()),
          jarPath.getFileName().toString(),
          null,
          null,
          jarPath,
          false,
          "Invalid or corrupt JAR: " + exception.getMessage()
      );
    }
  }

  private static URL createClassLoader(Path path) {
    try {
      return path.toUri().toURL();
    } catch (MalformedURLException exception) {
      throw new IllegalStateException("Invalid artifact URL: " + path, exception);
    }
  }

  private static String sha256(Path file) throws IOException {
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      byte[] bytes = Files.readAllBytes(file);
      return HexFormat.of().formatHex(digest.digest(bytes));
    } catch (NoSuchAlgorithmException exception) {
      throw new IllegalStateException("SHA-256 algorithm unavailable", exception);
    }
  }

  private static String safeSha256(Path file) {
    try {
      return sha256(file);
    } catch (Exception exception) {
      return "invalid-sha256";
    }
  }

  private static ErrorCode resolveErrorCode(ArtifactDescriptor descriptor) {
    if (descriptor.warning() != null && descriptor.warning().startsWith(COMPATIBILITY_MISMATCH_PREFIX)) {
      return ErrorCode.EXTENSION_INCOMPATIBLE;
    }
    return ErrorCode.DRIVER_INVALID;
  }

  private static ExtensionCompatibility evaluateExtensionCompatibility(Manifest manifest) {
    if (manifest == null) {
      return new ExtensionCompatibility(
          CompatibilityStatus.UNKNOWN,
          COMPATIBILITY_UNKNOWN_PREFIX + " missing manifest metadata"
      );
    }
    Attributes attributes = manifest.getMainAttributes();
    String declaredVersion = firstNonBlank(
        attributes.getValue("Liquibase-Core-Version"),
        attributes.getValue("Liquibase-Version"),
        attributes.getValue("Liquibase-Compatibility-Version")
    );
    if (declaredVersion == null) {
      return new ExtensionCompatibility(
          CompatibilityStatus.UNKNOWN,
          COMPATIBILITY_UNKNOWN_PREFIX
              + " expected manifest attribute Liquibase-Core-Version (or Liquibase-Version)"
      );
    }

    String runtimeVersion = currentLiquibaseVersion();
    if (declaredVersion.equals(runtimeVersion)) {
      return new ExtensionCompatibility(CompatibilityStatus.COMPATIBLE, null);
    }
    return new ExtensionCompatibility(
        CompatibilityStatus.INCOMPATIBLE,
        COMPATIBILITY_MISMATCH_PREFIX + " requires " + declaredVersion + " but runtime is " + runtimeVersion
    );
  }

  private static String firstNonBlank(String... values) {
    for (String value : values) {
      if (value == null) {
        continue;
      }
      String trimmed = value.trim();
      if (!trimmed.isEmpty()) {
        return trimmed;
      }
    }
    return null;
  }

  private static String currentLiquibaseVersion() {
    String runtimeVersion = Liquibase.class.getPackage().getImplementationVersion();
    if (runtimeVersion == null || runtimeVersion.isBlank()) {
      return PINNED_LIQUIBASE_VERSION;
    }
    return runtimeVersion;
  }

  private final class ArtifactRuntimeHandle implements ArtifactRuntime {

    private final ArtifactId id;
    private final RuntimeEntry entry;
    private volatile boolean closed;

    private ArtifactRuntimeHandle(ArtifactId id, RuntimeEntry entry) {
      this.id = id;
      this.entry = entry;
    }

    @Override
    public ClassLoader classLoader() {
      return entry.classLoader;
    }

    @Override
    public void close() {
      if (closed) {
        return;
      }
      closed = true;
      int remaining = entry.references.decrementAndGet();
      if (remaining == 0) {
        runtimes.remove(id);
        try {
          entry.classLoader.close();
        } catch (IOException exception) {
          throw new IllegalStateException("Failed to close classloader", exception);
        }
      }
    }
  }

  private static final class RuntimeEntry {
    private final IsolatedArtifactClassLoader classLoader;
    private final AtomicInteger references = new AtomicInteger(0);

    private RuntimeEntry(URL artifactUrl) {
      this.classLoader = new IsolatedArtifactClassLoader(artifactUrl);
    }
  }

  private enum CompatibilityStatus {
    COMPATIBLE,
    INCOMPATIBLE,
    UNKNOWN
  }

  private record ExtensionCompatibility(CompatibilityStatus status, String message) {
  }
}
