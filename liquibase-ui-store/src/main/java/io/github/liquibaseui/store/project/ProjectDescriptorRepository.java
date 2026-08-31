package io.github.liquibaseui.store.project;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import io.github.liquibaseui.core.domain.project.ArtifactId;
import io.github.liquibaseui.core.domain.project.ArtifactBundleRef;
import io.github.liquibaseui.core.domain.project.ChangelogRoots;
import io.github.liquibaseui.core.domain.project.ConnectionEndpoint;
import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.core.domain.project.CredentialId;
import io.github.liquibaseui.core.domain.project.DatabaseConnection;
import io.github.liquibaseui.core.domain.project.EngineType;
import io.github.liquibaseui.core.domain.project.Environment;
import io.github.liquibaseui.core.domain.project.EnvironmentId;
import io.github.liquibaseui.core.domain.project.EnvironmentRank;
import io.github.liquibaseui.core.domain.project.LogicalDatabase;
import io.github.liquibaseui.core.domain.project.LogicalDatabaseId;
import io.github.liquibaseui.core.domain.project.Project;
import io.github.liquibaseui.core.domain.project.ProjectId;
import io.github.liquibaseui.core.port.ProjectRepository;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

public class ProjectDescriptorRepository implements ProjectRepository {

  private static final String DESCRIPTOR_NAME = "liquibase-ui.yaml";
  private static final String DESCRIPTOR_BACKUP_NAME = "liquibase-ui.yaml.bak";
  private static final Pattern SECRET_LIKE_KEY = Pattern.compile(
      ".*(password|passwd|secret|token|private[_-]?key|passphrase).*",
      Pattern.CASE_INSENSITIVE
  );

  private final ObjectMapper yamlMapper;
  private final RecentProjectsStore recentProjectsStore;
  private final LiquibasePropertiesImporter liquibasePropertiesImporter;

  public ProjectDescriptorRepository() {
    this(defaultAppHome());
  }

  public ProjectDescriptorRepository(Path appHome) {
    this.yamlMapper = new ObjectMapper(new YAMLFactory())
        .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
    this.recentProjectsStore = new RecentProjectsStore(appHome);
    this.liquibasePropertiesImporter = new LiquibasePropertiesImporter();
  }

  @Override
  public Optional<Project> load(Path rootPath) {
    Path normalizedRoot = normalizedRootPath(rootPath);
    Path descriptorPath = descriptorPath(normalizedRoot);
    if (!Files.exists(descriptorPath)) {
      return Optional.empty();
    }

    try {
      Map<String, Object> tree = yamlMapper.readValue(
          descriptorPath.toFile(),
          new TypeReference<>() {
          }
      );
      validateNoSecretLikeKeys(tree, "");
      ProjectDescriptor descriptor = yamlMapper.convertValue(tree, ProjectDescriptor.class);
      Project project = toDomain(normalizedRoot, descriptor);
      recentProjectsStore.touch(normalizedRoot);
      return Optional.of(project);
    } catch (IOException exception) {
      throw new IllegalStateException("Failed to read project descriptor from " + descriptorPath, exception);
    }
  }

  @Override
  public Project initialize(Path rootPath, String projectName) {
    Path normalizedRoot = normalizedRootPath(rootPath);
    Project project = new Project(
        ProjectId.random(),
        projectName,
        1,
        normalizedRoot,
        List.of(new Environment(EnvironmentId.random(), "dev", new EnvironmentRank(1), false)),
        List.of(),
        List.of()
    );
    return save(project);
  }

  @Override
  public Project save(Project project) {
    Objects.requireNonNull(project, "project is required");
    Path rootPath = normalizedRootPath(project.rootPath());
    Path descriptorPath = descriptorPath(rootPath);
    ProjectDescriptor descriptor = fromDomain(project);

    try {
      Files.createDirectories(rootPath);
      Path tempPath = descriptorPath.resolveSibling(DESCRIPTOR_NAME + ".tmp");
      yamlMapper.writeValue(tempPath.toFile(), descriptor);

      if (Files.exists(descriptorPath)) {
        Path backupPath = descriptorPath.resolveSibling(DESCRIPTOR_BACKUP_NAME);
        Files.copy(descriptorPath, backupPath, StandardCopyOption.REPLACE_EXISTING);
      }

      Files.move(tempPath, descriptorPath, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
      recentProjectsStore.touch(rootPath);
      return project;
    } catch (IOException exception) {
      throw new IllegalStateException("Failed to write project descriptor to " + descriptorPath, exception);
    }
  }

  @Override
  public List<Path> recentProjects() {
    return recentProjectsStore.read();
  }

  @Override
  public ImportResult importLiquibaseProperties(Path rootPath, Path propertiesPath) {
    Path normalizedRoot = normalizedRootPath(rootPath);
    LiquibasePropertiesImporter.ImportData importData = liquibasePropertiesImporter.parse(propertiesPath);
    String defaultProjectName = normalizedRoot.getFileName() == null
        ? "Imported project"
        : normalizedRoot.getFileName().toString();
    Project baseProject = load(normalizedRoot).orElseGet(() -> initialize(normalizedRoot, defaultProjectName));
    Project importedProject = applyImport(baseProject, normalizedRoot, importData);
    Project saved = save(importedProject);
    return new ImportResult(saved, importData.unsupportedKeys(), importData.skippedSecretKeys());
  }

  private static Project applyImport(
      Project baseProject,
      Path projectRoot,
      LiquibasePropertiesImporter.ImportData importData
  ) {
    List<Environment> environments = new ArrayList<>(baseProject.environments());
    Environment environment;
    if (environments.isEmpty()) {
      environment = new Environment(EnvironmentId.random(), "dev", new EnvironmentRank(1), false);
      environments.add(environment);
    } else {
      environment = environments.getFirst();
    }

    List<LogicalDatabase> logicalDatabases = new ArrayList<>(baseProject.logicalDatabases());
    LogicalDatabase logicalDatabase;
    if (logicalDatabases.isEmpty()) {
      String logicalDatabaseName = importData.defaultSchemaName()
          .or(() -> inferDatabaseName(importData.url()))
          .orElse("default");
      Path changelogRoot = resolveChangelogRoot(projectRoot, importData.changelogFile().orElse("db/changelog.yaml"));
      logicalDatabase = new LogicalDatabase(
          LogicalDatabaseId.random(),
          logicalDatabaseName,
          new ChangelogRoots(changelogRoot, null)
      );
      logicalDatabases.add(logicalDatabase);
    } else {
      logicalDatabase = logicalDatabases.getFirst();
    }

    EngineType engineType = resolveEngineType(importData.url(), importData.driver());
    ConnectionEndpoint endpoint = resolveEndpoint(engineType, importData.url(), logicalDatabase.name());
    String username = importData.username().orElse("liquibase");
    ArtifactId artifactRef = resolveArtifactRef(engineType, importData.driver(), importData.classpath());
    ArtifactBundleRef artifactBundleRef = engineType == EngineType.MONGODB
        ? new ArtifactBundleRef("imported-liquibase-mongodb", List.of("imported-mongodb-driver"))
        : null;

    String connectionName = logicalDatabase.name() + "-" + environment.name() + "-imported";
    DatabaseConnection importedConnection = new DatabaseConnection(
        ConnectionId.random(),
        connectionName,
        environment.id(),
        logicalDatabase.id(),
        engineType,
        endpoint,
        username,
        CredentialId.random(),
        artifactRef,
        artifactBundleRef
    );

    List<DatabaseConnection> connections = new ArrayList<>(baseProject.connections());
    connections.add(importedConnection);

    return new Project(
        baseProject.id(),
        baseProject.name(),
        baseProject.descriptorVersion(),
        baseProject.rootPath(),
        environments,
        logicalDatabases,
        connections
    );
  }

  private static Project toDomain(Path rootPath, ProjectDescriptor descriptor) {
    validateDescriptorVersion(descriptor.schemaVersion);
    if (descriptor.project == null) {
      throw new IllegalArgumentException("project section is required");
    }

    List<Environment> environments = new ArrayList<>();
    for (DescriptorEnvironment environment : safeList(descriptor.environments)) {
      environments.add(new Environment(
          new EnvironmentId(UUID.fromString(environment.id)),
          environment.name,
          new EnvironmentRank(environment.rank),
          environment.protectedEnvironment
      ));
    }

    Map<LogicalDatabaseId, LogicalDatabase> logicalDatabasesById = new HashMap<>();
    for (DescriptorLogicalDatabase logicalDatabase : safeList(descriptor.logicalDatabases)) {
      validateRelativePathContained(rootPath, logicalDatabase.changelogs.ddl);
      if (logicalDatabase.changelogs.dml != null) {
        validateRelativePathContained(rootPath, logicalDatabase.changelogs.dml);
      }

      LogicalDatabase mapped = new LogicalDatabase(
          new LogicalDatabaseId(UUID.fromString(logicalDatabase.id)),
          logicalDatabase.name,
          new ChangelogRoots(
              Path.of(logicalDatabase.changelogs.ddl),
              logicalDatabase.changelogs.dml == null ? null : Path.of(logicalDatabase.changelogs.dml)
          )
      );
      logicalDatabasesById.put(mapped.id(), mapped);
    }

    List<DatabaseConnection> connections = new ArrayList<>();
    for (DescriptorConnection connection : safeList(descriptor.connections)) {
      EngineType engineType = EngineType.valueOf(connection.engine);
      DatabaseConnection mapped = new DatabaseConnection(
          new ConnectionId(UUID.fromString(connection.id)),
          connection.name,
          new EnvironmentId(UUID.fromString(connection.environmentId)),
          new LogicalDatabaseId(UUID.fromString(connection.logicalDatabaseId)),
          engineType,
          toEndpoint(connection.endpoint, engineType),
          connection.username,
          new CredentialId(UUID.fromString(connection.credentialRef)),
          new ArtifactId(connection.artifactRef.sha256, connection.artifactRef.mavenCoordinates),
          toArtifactBundleRef(connection.artifactBundleRef),
          toSshTunnelProfile(connection.sshTunnel)
      );
      connections.add(mapped);
    }

    return new Project(
        new ProjectId(UUID.fromString(descriptor.project.id)),
        descriptor.project.name,
        descriptor.schemaVersion,
        rootPath,
        environments,
        List.copyOf(logicalDatabasesById.values()),
        connections
    );
  }

  private static ProjectDescriptor fromDomain(Project project) {
    ProjectDescriptor descriptor = new ProjectDescriptor();
    descriptor.schemaVersion = project.descriptorVersion();
    descriptor.project = new DescriptorProject();
    descriptor.project.id = project.id().value().toString();
    descriptor.project.name = project.name();

    descriptor.environments = new ArrayList<>();
    for (Environment environment : project.environments()) {
      DescriptorEnvironment mapped = new DescriptorEnvironment();
      mapped.id = environment.id().value().toString();
      mapped.name = environment.name();
      mapped.rank = environment.rank().value();
      mapped.protectedEnvironment = environment.protectedEnvironment();
      descriptor.environments.add(mapped);
    }

    descriptor.logicalDatabases = new ArrayList<>();
    for (LogicalDatabase logicalDatabase : project.logicalDatabases()) {
      DescriptorLogicalDatabase mapped = new DescriptorLogicalDatabase();
      mapped.id = logicalDatabase.id().value().toString();
      mapped.name = logicalDatabase.name();
      mapped.changelogs = new DescriptorChangelogs();
      mapped.changelogs.ddl = logicalDatabase.changelogs().ddlRoot().toString();
      mapped.changelogs.dml = logicalDatabase.changelogs().dmlRootOptional().map(Path::toString).orElse(null);
      descriptor.logicalDatabases.add(mapped);
    }

    descriptor.connections = new ArrayList<>();
    for (DatabaseConnection connection : project.connections()) {
      DescriptorConnection mapped = new DescriptorConnection();
      mapped.id = connection.id().value().toString();
      mapped.name = connection.name();
      mapped.environmentId = connection.environmentId().value().toString();
      mapped.logicalDatabaseId = connection.logicalDatabaseId().value().toString();
      mapped.engine = connection.engine().name();
      mapped.endpoint = new DescriptorEndpoint();
      mapped.endpoint.host = connection.endpoint().host();
      mapped.endpoint.port = connection.endpoint().hasNetworkCoordinates() ? connection.endpoint().port() : null;
      mapped.endpoint.database = connection.endpoint().database();
      mapped.endpoint.jdbcUrlOverride = connection.endpoint().jdbcUrlOverride();
      mapped.endpoint.connectionString = connection.endpoint().connectionString();
      mapped.username = connection.username();
      mapped.credentialRef = connection.credentialRef().value().toString();
      mapped.artifactRef = new DescriptorArtifactRef();
      mapped.artifactRef.sha256 = connection.artifactRef().sha256();
      mapped.artifactRef.mavenCoordinates = connection.artifactRef().mavenCoordinates();
      connection.artifactBundleRefOptional().ifPresent(bundle -> {
        mapped.artifactBundleRef = new DescriptorArtifactBundleRef();
        mapped.artifactBundleRef.extensionSha256 = bundle.extensionSha256();
        mapped.artifactBundleRef.dependencySha256 = bundle.dependencySha256();
      });
      connection.sshTunnelProfileOptional().ifPresent(tunnel -> {
        mapped.sshTunnel = new DescriptorSshTunnel();
        mapped.sshTunnel.enabled = true;
        mapped.sshTunnel.sshHost = tunnel.sshHost();
        mapped.sshTunnel.sshPort = tunnel.sshPort();
        mapped.sshTunnel.sshUser = tunnel.sshUser();
        mapped.sshTunnel.identityPath = tunnel.privateKeyPath();
        mapped.sshTunnel.remoteHost = tunnel.remoteHost();
        mapped.sshTunnel.remotePort = tunnel.remotePort();
        mapped.sshTunnel.localPort = tunnel.localPort();
      });
      descriptor.connections.add(mapped);
    }

    return descriptor;
  }

  private static <T> List<T> safeList(List<T> items) {
    return items == null ? List.of() : List.copyOf(items);
  }

  private static ConnectionEndpoint toEndpoint(DescriptorEndpoint endpoint, EngineType engineType) {
    DescriptorEndpoint safeEndpoint = endpoint == null ? new DescriptorEndpoint() : endpoint;
    int mappedPort = safeEndpoint.port == null ? 0 : safeEndpoint.port;
    if (engineType.supportsJdbc()) {
      return new ConnectionEndpoint(
          safeEndpoint.host,
          mappedPort,
          safeEndpoint.database,
          safeEndpoint.jdbcUrlOverride
      );
    }
    return new ConnectionEndpoint(
        safeEndpoint.host,
        mappedPort,
        safeEndpoint.database,
        safeEndpoint.jdbcUrlOverride,
        safeEndpoint.connectionString
    );
  }

  private static ArtifactBundleRef toArtifactBundleRef(DescriptorArtifactBundleRef artifactBundleRef) {
    if (artifactBundleRef == null) {
      return null;
    }
    if (artifactBundleRef.extensionSha256 == null && safeList(artifactBundleRef.dependencySha256).isEmpty()) {
      return null;
    }
    return new ArtifactBundleRef(artifactBundleRef.extensionSha256, safeList(artifactBundleRef.dependencySha256));
  }

  private static DatabaseConnection.SshTunnelProfile toSshTunnelProfile(DescriptorSshTunnel tunnel) {
    if (tunnel == null || !tunnel.enabled) {
      return null;
    }
    int sshPort = tunnel.sshPort == null ? 22 : tunnel.sshPort;
    Integer localPort = tunnel.localPort == null || tunnel.localPort <= 0 ? null : tunnel.localPort;
    return new DatabaseConnection.SshTunnelProfile(
        tunnel.sshHost,
        sshPort,
        tunnel.sshUser,
        tunnel.identityPath,
        tunnel.remoteHost,
        tunnel.remotePort,
        localPort
    );
  }

  private static void validateDescriptorVersion(int schemaVersion) {
    if (schemaVersion < 1) {
      throw new IllegalArgumentException("schemaVersion must be >= 1");
    }
  }

  private static void validateRelativePathContained(Path rootPath, String relativePath) {
    if (relativePath == null || relativePath.trim().isEmpty()) {
      throw new IllegalArgumentException("changelog path is required");
    }
    Path candidate = Path.of(relativePath);
    if (candidate.isAbsolute()) {
      throw new IllegalArgumentException("changelog path must be relative");
    }
    Path resolved = rootPath.resolve(candidate).normalize();
    if (!resolved.startsWith(rootPath)) {
      throw new IllegalArgumentException("changelog path must stay inside project root");
    }
  }

  @SuppressWarnings("unchecked")
  private static void validateNoSecretLikeKeys(Map<String, Object> values, String path) {
    for (Map.Entry<String, Object> entry : values.entrySet()) {
      String key = entry.getKey();
      String keyPath = path.isEmpty() ? key : path + "." + key;
      if (SECRET_LIKE_KEY.matcher(key).matches()) {
        throw new IllegalArgumentException("Descriptor must not contain secret-like key: " + keyPath);
      }
      Object value = entry.getValue();
      if (value instanceof Map<?, ?> childMap) {
        validateNoSecretLikeKeys((Map<String, Object>) childMap, keyPath);
      } else if (value instanceof List<?> childList) {
        for (Object item : childList) {
          if (item instanceof Map<?, ?> listMap) {
            validateNoSecretLikeKeys((Map<String, Object>) listMap, keyPath);
          }
        }
      }
    }
  }

  private static Path defaultAppHome() {
    return Path.of(System.getProperty("user.home"), ".liquibase-ui");
  }

  private static Path normalizedRootPath(Path rootPath) {
    Objects.requireNonNull(rootPath, "rootPath is required");
    return rootPath.toAbsolutePath().normalize();
  }

  private static Path descriptorPath(Path rootPath) {
    return rootPath.resolve(DESCRIPTOR_NAME);
  }

  private static Path resolveChangelogRoot(Path rootPath, String configuredPath) {
    String normalizedInput = configuredPath == null ? "" : configuredPath.trim();
    if (normalizedInput.isEmpty()) {
      throw new IllegalArgumentException("changelog path is required");
    }
    Path candidate = Path.of(normalizedInput);
    Path resolved = candidate.isAbsolute() ? candidate.normalize() : rootPath.resolve(candidate).normalize();
    if (!resolved.startsWith(rootPath)) {
      throw new IllegalArgumentException("changelog path must stay inside project root");
    }
    return rootPath.relativize(resolved);
  }

  private static EngineType resolveEngineType(Optional<String> url, Optional<String> driver) {
    String source = (url.orElse("") + " " + driver.orElse("")).toLowerCase();
    if (source.contains("mongodb://") || source.contains("mongodb+srv://") || source.contains("mongodb")) {
      return EngineType.MONGODB;
    }
    if (source.contains("jdbc:oracle:") || source.contains("oracle")) {
      return EngineType.ORACLE;
    }
    if (source.contains("jdbc:sqlserver:") || source.contains("sqlserver") || source.contains("mssql")) {
      return EngineType.SQLSERVER;
    }
    if (source.contains("jdbc:sqlite:") || source.contains("sqlite")) {
      return EngineType.SQLITE;
    }
    if (source.contains("jdbc:h2:") || source.contains("h2")) {
      return EngineType.H2;
    }
    if (source.contains("jdbc:postgresql:") && source.contains("cockroach")) {
      return EngineType.COCKROACHDB;
    }
    if (source.contains("jdbc:cockroachdb:") || source.contains("cockroach")) {
      return EngineType.COCKROACHDB;
    }
    if (source.contains("jdbc:mariadb:") || source.contains("mariadb")) {
      return EngineType.MARIADB;
    }
    if (source.contains("jdbc:mysql:") || source.contains("mysql")) {
      return EngineType.MYSQL;
    }
    return EngineType.POSTGRESQL;
  }

  private static ConnectionEndpoint resolveEndpoint(EngineType engineType, Optional<String> url, String fallbackDatabase) {
    String databaseName = inferDatabaseName(url).orElse(fallbackDatabase);
    if (engineType == EngineType.MONGODB) {
      String connectionString = url.orElse("mongodb://localhost:27017/" + databaseName);
      return ConnectionEndpoint.mongo(connectionString, databaseName);
    }

    String jdbcUrl = url.orElse(defaultJdbcUrl(engineType, databaseName));
    if (!engineType.capabilities().requiresHostAndPort()) {
      return new ConnectionEndpoint(null, 0, databaseName, jdbcUrl);
    }
    try {
      URI uri = URI.create(jdbcUrl.substring("jdbc:".length()));
      String host = uri.getHost() == null || uri.getHost().isBlank() ? "localhost" : uri.getHost();
      int port = uri.getPort() > 0 ? uri.getPort() : defaultPort(engineType);
      String database = extractDatabaseFromUri(uri).orElse(databaseName);
      return new ConnectionEndpoint(host, port, database, jdbcUrl);
    } catch (RuntimeException exception) {
      return new ConnectionEndpoint("localhost", defaultPort(engineType), databaseName, jdbcUrl);
    }
  }

  private static String defaultJdbcUrl(EngineType engineType, String databaseName) {
    return switch (engineType) {
      case ORACLE -> "jdbc:oracle:thin:@localhost:1521/" + databaseName;
      case SQLSERVER -> "jdbc:sqlserver://localhost:1433;databaseName=" + databaseName;
      case SQLITE -> "jdbc:sqlite:" + databaseName + ".db";
      case H2 -> "jdbc:h2:tcp://localhost:9092/~/" + databaseName;
      case COCKROACHDB -> "jdbc:postgresql://localhost:26257/" + databaseName + "?sslmode=disable";
      case MARIADB -> "jdbc:mariadb://localhost:3306/" + databaseName;
      case MYSQL -> "jdbc:mysql://localhost:3306/" + databaseName;
      case POSTGRESQL -> "jdbc:postgresql://localhost:5432/" + databaseName;
      case MONGODB -> throw new IllegalArgumentException("MongoDB does not use JDBC URL");
    };
  }

  private static int defaultPort(EngineType engineType) {
    return switch (engineType) {
      case POSTGRESQL -> 5432;
      case ORACLE -> 1521;
      case SQLSERVER -> 1433;
      case H2 -> 9092;
      case COCKROACHDB -> 26257;
      case SQLITE -> 0;
      case MYSQL, MARIADB -> 3306;
      case MONGODB -> 27017;
    };
  }

  private static Optional<String> inferDatabaseName(Optional<String> url) {
    if (url.isEmpty()) {
      return Optional.empty();
    }
    String value = url.get().trim();
    if (value.isEmpty()) {
      return Optional.empty();
    }
    if (value.startsWith("jdbc:")) {
      try {
        return extractDatabaseFromUri(URI.create(value.substring("jdbc:".length())));
      } catch (RuntimeException exception) {
        return Optional.empty();
      }
    }
    if (value.startsWith("mongodb://") || value.startsWith("mongodb+srv://")) {
      try {
        return extractDatabaseFromUri(URI.create(value));
      } catch (RuntimeException exception) {
        return Optional.empty();
      }
    }
    return Optional.empty();
  }

  private static Optional<String> extractDatabaseFromUri(URI uri) {
    String path = uri.getPath();
    if (path == null || path.isBlank() || "/".equals(path)) {
      return Optional.empty();
    }
    String candidate = path.startsWith("/") ? path.substring(1) : path;
    int queryIndex = candidate.indexOf('?');
    if (queryIndex >= 0) {
      candidate = candidate.substring(0, queryIndex);
    }
    if (candidate.isBlank()) {
      return Optional.empty();
    }
    return Optional.of(candidate);
  }

  private static ArtifactId resolveArtifactRef(EngineType engineType, Optional<String> driver, Optional<String> classpath) {
    String explicit = driver.or(() -> classpath).orElse("").trim();
    String coordinates;
    if (explicit.contains(":")) {
      coordinates = explicit;
    } else if (explicit.endsWith(".jar")) {
      coordinates = "local:file:" + Path.of(explicit).getFileName();
    } else {
      coordinates = switch (engineType) {
        case POSTGRESQL -> "org.postgresql:postgresql:42.7.3";
        case MYSQL -> "com.mysql:mysql-connector-j:9.0.0";
        case MARIADB -> "org.mariadb.jdbc:mariadb-java-client:3.4.1";
        case ORACLE -> "com.oracle.database.jdbc:ojdbc11:23.3.0.23.09";
        case SQLSERVER -> "com.microsoft.sqlserver:mssql-jdbc:12.8.1.jre11";
        case SQLITE -> "org.xerial:sqlite-jdbc:3.46.1.3";
        case H2 -> "com.h2database:h2:2.3.232";
        case COCKROACHDB -> "org.postgresql:postgresql:42.7.3";
        case MONGODB -> "org.mongodb:mongodb-driver-sync:5.1.2";
      };
    }
    String sha = "imported-" + engineType.name().toLowerCase();
    return new ArtifactId(sha, coordinates);
  }

  static final class ProjectDescriptor {
    public int schemaVersion = 1;
    public DescriptorProject project;
    public List<DescriptorEnvironment> environments = List.of();
    public List<DescriptorLogicalDatabase> logicalDatabases = List.of();
    public List<DescriptorConnection> connections = List.of();
  }

  static final class DescriptorProject {
    public String id;
    public String name;
  }

  static final class DescriptorEnvironment {
    public String id;
    public String name;
    public int rank;
    public boolean protectedEnvironment;
  }

  static final class DescriptorLogicalDatabase {
    public String id;
    public String name;
    public DescriptorChangelogs changelogs = new DescriptorChangelogs();
  }

  static final class DescriptorChangelogs {
    public String ddl;
    public String dml;
  }

  static final class DescriptorConnection {
    public String id;
    public String name;
    public String environmentId;
    public String logicalDatabaseId;
    public String engine;
    public DescriptorEndpoint endpoint = new DescriptorEndpoint();
    public String username;
    public String credentialRef;
    public DescriptorArtifactRef artifactRef = new DescriptorArtifactRef();
    public DescriptorArtifactBundleRef artifactBundleRef;
    public DescriptorSshTunnel sshTunnel;
  }

  static final class DescriptorEndpoint {
    public String host;
    public Integer port;
    public String database;
    public String jdbcUrlOverride;
    public String connectionString;
  }

  static final class DescriptorArtifactRef {
    public String sha256;
    public String mavenCoordinates;
  }

  static final class DescriptorArtifactBundleRef {
    public String extensionSha256;
    public List<String> dependencySha256 = List.of();
  }

  static final class DescriptorSshTunnel {
    public boolean enabled;
    public String sshHost;
    public Integer sshPort;
    public String sshUser;
    public String identityPath;
    public String remoteHost;
    public int remotePort;
    public Integer localPort;
  }
}
