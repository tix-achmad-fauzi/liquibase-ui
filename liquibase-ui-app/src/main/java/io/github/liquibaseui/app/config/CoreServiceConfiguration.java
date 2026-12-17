package io.github.liquibaseui.app.config;

import io.github.liquibaseui.core.domain.project.ChangelogRoots;
import io.github.liquibaseui.core.port.ApprovalPolicy;
import io.github.liquibaseui.core.port.ArtifactRegistry;
import io.github.liquibaseui.core.port.AuditRepository;
import io.github.liquibaseui.core.port.ChangelogInspector;
import io.github.liquibaseui.core.port.ClockPort;
import io.github.liquibaseui.core.port.ConnectionDescriptorLookup;
import io.github.liquibaseui.core.port.ConnectionOperationLock;
import io.github.liquibaseui.core.port.ConnectionTester;
import io.github.liquibaseui.core.port.DatabaseStateReader;
import io.github.liquibaseui.core.port.DriftDetectionPort;
import io.github.liquibaseui.core.port.GitStatusPort;
import io.github.liquibaseui.core.port.MigrationEngine;
import io.github.liquibaseui.core.port.OsUserProvider;
import io.github.liquibaseui.core.port.ProjectRepository;
import io.github.liquibaseui.core.port.ProjectScaffolder;
import io.github.liquibaseui.core.port.SchemaToolsPort;
import io.github.liquibaseui.core.port.SecretStore;
import io.github.liquibaseui.core.service.AuditService;
import io.github.liquibaseui.core.service.ChangelogService;
import io.github.liquibaseui.core.service.ConnectionService;
import io.github.liquibaseui.core.service.DriftDetectionService;
import io.github.liquibaseui.core.service.EnvironmentService;
import io.github.liquibaseui.core.service.ExecutionService;
import io.github.liquibaseui.core.service.InMemoryConnectionOperationLock;
import io.github.liquibaseui.core.service.LockService;
import io.github.liquibaseui.core.service.OperationPlanner;
import io.github.liquibaseui.core.service.OverviewService;
import io.github.liquibaseui.core.service.ProjectService;
import io.github.liquibaseui.core.service.PromotionGateService;
import io.github.liquibaseui.core.service.RollbackService;
import io.github.liquibaseui.core.service.SchemaToolsService;
import io.github.liquibaseui.core.service.StatusService;
import io.github.liquibaseui.engine.artifact.FileSystemArtifactRegistry;
import io.github.liquibaseui.engine.error.ConnectionFailureClassifier;
import io.github.liquibaseui.engine.git.JGitGitStatusAdapter;
import io.github.liquibaseui.engine.jdbc.CockroachDbEngineAdapter;
import io.github.liquibaseui.engine.jdbc.H2EngineAdapter;
import io.github.liquibaseui.engine.jdbc.JdbcConnectionTester;
import io.github.liquibaseui.engine.jdbc.MariaDbEngineAdapter;
import io.github.liquibaseui.engine.jdbc.MysqlEngineAdapter;
import io.github.liquibaseui.engine.jdbc.OracleEngineAdapter;
import io.github.liquibaseui.engine.jdbc.PostgresqlEngineAdapter;
import io.github.liquibaseui.engine.jdbc.SqlServerEngineAdapter;
import io.github.liquibaseui.engine.jdbc.SqliteEngineAdapter;
import io.github.liquibaseui.engine.liquibase.changelog.LiquibaseChangelogInspector;
import io.github.liquibaseui.engine.jdbc.RelationalEngineAdapter;
import io.github.liquibaseui.engine.liquibase.execution.LiquibaseCommandRunner;
import io.github.liquibaseui.engine.liquibase.locks.LiquibaseLockAdapter;
import io.github.liquibaseui.engine.liquibase.execution.LiquibaseRollbackAdapter;
import io.github.liquibaseui.engine.liquibase.execution.LiquibaseRollbackSqlAdapter;
import io.github.liquibaseui.engine.liquibase.execution.LiquibaseUpdateExecutor;
import io.github.liquibaseui.engine.liquibase.execution.UpdateSqlMigrationEngine;
import io.github.liquibaseui.engine.liquibase.preview.LiquibasePreviewSqlGenerator;
import io.github.liquibaseui.engine.liquibase.status.LiquibaseDatabaseStateReader;
import io.github.liquibaseui.engine.liquibase.status.LiquibaseStatusSuppliers;
import io.github.liquibaseui.engine.liquibase.tools.LiquibaseDriftDetectionAdapter;
import io.github.liquibaseui.engine.liquibase.tools.LiquibaseSchemaToolsAdapter;
import io.github.liquibaseui.engine.runtime.LiquibaseConnectionRuntime;
import io.github.liquibaseui.engine.tunnel.JschSshTunnelGateway;
import io.github.liquibaseui.store.audit.H2AuditRepository;
import io.github.liquibaseui.store.project.ProjectDescriptorRepository;
import io.github.liquibaseui.store.project.ProjectSkeletonWriter;
import io.github.liquibaseui.store.vault.EncryptedSecretStore;
import java.nio.file.Path;
import java.time.Clock;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Wires the Spring-free core use cases and their store/engine adapters (docs/v7/TECH.md §2, §4).
 *
 * <p>Every file location comes from {@link LiquibaseUiProperties#dataDir()}; nothing here reads
 * {@code user.home}. Server-wide singletons: vault, audit store, artifact registry and the
 * per-connection operation lock.
 *
 * <p>Preview, update, rollback, status, history and changelog locks run through
 * {@link LiquibaseConnectionRuntime} against the connection resolved from the open projects
 * (v7 Tasks 10–12).
 */
@Configuration(proxyBeanMethods = false)
public class CoreServiceConfiguration {

  static final String VAULT_FILE = "vault.enc";
  static final String AUDIT_FILE = "audit.mv.db";

  // ---- Platform ------------------------------------------------------------------------------

  /** Server data directory: drivers/, extensions/, vault, audit, recent projects, logs. */
  @Bean
  public Path dataDirectory(LiquibaseUiProperties properties) {
    return properties.dataDir();
  }

  @Bean
  public Clock clock() {
    return Clock.systemUTC();
  }

  @Bean
  public ClockPort clockPort(Clock clock) {
    return clock::instant;
  }

  @Bean
  public ConnectionOperationLock connectionOperationLock() {
    return new InMemoryConnectionOperationLock();
  }

  @Bean
  public ApprovalPolicy approvalPolicy() {
    return ApprovalPolicy.allowAll();
  }

  // ---- Store adapters ------------------------------------------------------------------------

  @Bean
  public ProjectRepository projectRepository(LiquibaseUiProperties properties) {
    return new ProjectDescriptorRepository(properties.dataDir());
  }

  @Bean
  public SecretStore secretStore(LiquibaseUiProperties properties, Clock clock) {
    return new EncryptedSecretStore(properties.dataDir().resolve(VAULT_FILE), clock);
  }

  @Bean
  public AuditRepository auditRepository(LiquibaseUiProperties properties) {
    return new H2AuditRepository(properties.dataDir().resolve(AUDIT_FILE));
  }

  // ---- Engine adapters -----------------------------------------------------------------------

  @Bean
  public ArtifactRegistry artifactRegistry() {
    return new FileSystemArtifactRegistry();
  }

  @Bean
  public GitStatusPort gitStatusPort() {
    return new JGitGitStatusAdapter();
  }

  @Bean
  public ChangelogInspector changelogInspector() {
    return new LiquibaseChangelogInspector();
  }

  @Bean
  public ConnectionTester connectionTester(ArtifactRegistry artifactRegistry) {
    return new JdbcConnectionTester(
        artifactRegistry, new ConnectionFailureClassifier(), relationalAdapters(), new JschSshTunnelGateway());
  }

  /** One real connection per operation; the lookup is the server-wide open-project registry. */
  @Bean
  public LiquibaseConnectionRuntime liquibaseConnectionRuntime(
      ConnectionDescriptorLookup connectionDescriptorLookup,
      SecretStore secretStore,
      ArtifactRegistry artifactRegistry
  ) {
    return new LiquibaseConnectionRuntime(
        connectionDescriptorLookup,
        secretStore,
        artifactRegistry,
        relationalAdapters(),
        new JschSshTunnelGateway(),
        new ConnectionFailureClassifier()
    );
  }

  @Bean
  public LiquibaseCommandRunner liquibaseCommandRunner(LiquibaseConnectionRuntime liquibaseConnectionRuntime) {
    return new LiquibaseCommandRunner(liquibaseConnectionRuntime);
  }

  /** Lock-release plans from {@code ExecutionService} are executed by the lock adapter. */
  @Bean
  public LiquibaseUpdateExecutor liquibaseUpdateExecutor(
      LiquibaseCommandRunner liquibaseCommandRunner,
      LiquibaseLockAdapter liquibaseLockAdapter
  ) {
    return new LiquibaseUpdateExecutor(liquibaseCommandRunner, liquibaseLockAdapter);
  }

  @Bean
  public LiquibaseLockAdapter liquibaseLockAdapter(LiquibaseCommandRunner liquibaseCommandRunner) {
    return new LiquibaseLockAdapter(liquibaseCommandRunner);
  }

  @Bean
  public LiquibaseStatusSuppliers liquibaseStatusSuppliers(LiquibaseCommandRunner liquibaseCommandRunner) {
    return new LiquibaseStatusSuppliers(liquibaseCommandRunner);
  }

  @Bean
  public LiquibaseRollbackAdapter liquibaseRollbackAdapter(LiquibaseCommandRunner liquibaseCommandRunner) {
    return new LiquibaseRollbackAdapter(liquibaseCommandRunner);
  }

  @Bean
  public LiquibaseRollbackSqlAdapter liquibaseRollbackSqlAdapter(LiquibaseCommandRunner liquibaseCommandRunner) {
    return new LiquibaseRollbackSqlAdapter(liquibaseCommandRunner);
  }

  static List<RelationalEngineAdapter> relationalAdapters() {
    return List.of(
        new PostgresqlEngineAdapter(),
        new MysqlEngineAdapter(),
        new MariaDbEngineAdapter(),
        new OracleEngineAdapter(),
        new SqlServerEngineAdapter(),
        new SqliteEngineAdapter(),
        new H2EngineAdapter(),
        new CockroachDbEngineAdapter()
    );
  }

  @Bean
  public SchemaToolsPort schemaToolsPort(LiquibaseConnectionRuntime liquibaseConnectionRuntime) {
    return new LiquibaseSchemaToolsAdapter(liquibaseConnectionRuntime);
  }

  @Bean
  public DriftDetectionPort driftDetectionPort(SchemaToolsPort schemaToolsPort) {
    return new LiquibaseDriftDetectionAdapter(schemaToolsPort);
  }

  /**
   * Preview ({@code update-sql}) and execution ({@code update}, {@code update-count}, rollbacks) by
   * Liquibase. {@code PreviewMigrationEngine} is deliberately not wired: its {@code execute} only
   * reports success.
   */
  @Bean
  public MigrationEngine migrationEngine(
      LiquibaseCommandRunner liquibaseCommandRunner,
      LiquibaseUpdateExecutor liquibaseUpdateExecutor,
      ClockPort clockPort
  ) {
    return new UpdateSqlMigrationEngine(
        new LiquibasePreviewSqlGenerator(liquibaseCommandRunner),
        liquibaseUpdateExecutor,
        liquibaseUpdateExecutor,
        liquibaseUpdateExecutor,
        clockPort
    );
  }

  /** Status and history through Liquibase; unscoped calls read the DDL tracking table. */
  @Bean
  public DatabaseStateReader databaseStateReader(LiquibaseStatusSuppliers suppliers) {
    return new LiquibaseDatabaseStateReader(
        connectionId -> suppliers.status(connectionId, ChangelogRoots.DDL_TRACKING_TABLE),
        connectionId -> suppliers.history(connectionId, ChangelogRoots.DDL_TRACKING_TABLE),
        suppliers::status,
        suppliers::history
    );
  }

  // ---- Core use cases ------------------------------------------------------------------------

  @Bean
  public EnvironmentService environmentService() {
    return new EnvironmentService();
  }

  @Bean
  public ProjectScaffolder projectScaffolder() {
    return new ProjectSkeletonWriter();
  }

  @Bean
  public ProjectService projectService(
      ProjectRepository projectRepository,
      EnvironmentService environmentService,
      ProjectScaffolder projectScaffolder
  ) {
    return new ProjectService(projectRepository, environmentService, projectScaffolder);
  }

  @Bean
  public ConnectionService connectionService(
      ArtifactRegistry artifactRegistry,
      SecretStore secretStore,
      ConnectionTester connectionTester
  ) {
    return new ConnectionService(artifactRegistry, secretStore, connectionTester);
  }

  @Bean
  public ChangelogService changelogService(ChangelogInspector changelogInspector) {
    return new ChangelogService(changelogInspector);
  }

  @Bean
  public StatusService statusService(DatabaseStateReader databaseStateReader) {
    return new StatusService(databaseStateReader);
  }

  @Bean
  public OperationPlanner operationPlanner(MigrationEngine migrationEngine, ClockPort clockPort) {
    return new OperationPlanner(migrationEngine, clockPort);
  }

  @Bean
  public ExecutionService executionService(
      MigrationEngine migrationEngine,
      AuditRepository auditRepository,
      ClockPort clockPort,
      OsUserProvider osUserProvider,
      ConnectionOperationLock connectionOperationLock,
      ApprovalPolicy approvalPolicy
  ) {
    return new ExecutionService(
        migrationEngine,
        auditRepository,
        clockPort,
        osUserProvider,
        connectionOperationLock,
        approvalPolicy
    );
  }

  @Bean
  public PromotionGateService promotionGateService() {
    return new PromotionGateService();
  }

  @Bean
  public OverviewService overviewService(ClockPort clockPort) {
    return new OverviewService(clockPort);
  }

  @Bean
  public AuditService auditService(AuditRepository auditRepository, ClockPort clockPort,
      OsUserProvider osUserProvider) {
    return new AuditService(auditRepository, clockPort, osUserProvider);
  }

  @Bean
  public LockService lockService(LiquibaseLockAdapter liquibaseLockAdapter) {
    return new LockService(liquibaseLockAdapter, liquibaseLockAdapter);
  }

  @Bean
  public RollbackService rollbackService(
      OperationPlanner operationPlanner,
      LiquibaseRollbackAdapter liquibaseRollbackAdapter,
      LiquibaseRollbackSqlAdapter liquibaseRollbackSqlAdapter
  ) {
    return new RollbackService(
        operationPlanner,
        liquibaseRollbackAdapter,
        liquibaseRollbackAdapter,
        liquibaseRollbackSqlAdapter
    );
  }

  @Bean
  public SchemaToolsService schemaToolsService(SchemaToolsPort schemaToolsPort) {
    return new SchemaToolsService(schemaToolsPort);
  }

  @Bean
  public DriftDetectionService driftDetectionService(DriftDetectionPort driftDetectionPort) {
    return new DriftDetectionService(driftDetectionPort);
  }
}
