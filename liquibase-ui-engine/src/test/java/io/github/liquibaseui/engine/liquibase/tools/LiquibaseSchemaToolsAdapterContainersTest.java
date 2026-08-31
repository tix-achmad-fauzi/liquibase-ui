package io.github.liquibaseui.engine.liquibase.tools;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.liquibaseui.core.port.SchemaToolsPort;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
class LiquibaseSchemaToolsAdapterContainersTest {

  @Container
  static PostgreSQLContainer<?> referenceDb = new PostgreSQLContainer<>("postgres:16-alpine");

  @Container
  static PostgreSQLContainer<?> targetDb = new PostgreSQLContainer<>("postgres:16-alpine");

  @TempDir
  Path tempDir;

  private final LiquibaseSchemaToolsAdapter adapter = new LiquibaseSchemaToolsAdapter();

  @Test
  void diff_whenReferenceHasExtraTable_reportsDifferences() throws Exception {
    createTable(referenceDb, "orders");

    SchemaToolsPort.SchemaDiffResult result = adapter.diff(new SchemaToolsPort.SchemaDiffRequest(
        jdbc(referenceDb),
        jdbc(targetDb),
        null
    ));

    assertThat(result.hasDifferences()).isTrue();
    assertThat(String.join("\n", result.lines()).toLowerCase()).contains("table");
  }

  @Test
  void generateChangelog_whenDatabaseHasTables_writesChangelogFile() throws Exception {
    createTable(referenceDb, "customers");
    SchemaToolsPort.GenerateChangelogRequest request = new SchemaToolsPort.GenerateChangelogRequest(
        jdbc(referenceDb),
        tempDir,
        Path.of("db/generated/changelog.xml")
    );

    SchemaToolsPort.GenerateChangelogPlan plan = adapter.planGenerateChangelog(request);
    SchemaToolsPort.GenerateChangelogResult result = adapter.generateChangelog(request);

    Path written = tempDir.resolve(result.outputPath()).normalize();
    assertThat(plan.previewText()).contains("Generate changelog");
    assertThat(Files.exists(written)).isTrue();
    String content = Files.readString(written);
    assertThat(content).contains("databaseChangeLog");
  }

  private static void createTable(PostgreSQLContainer<?> container, String tableName) throws Exception {
    try (Connection connection = DriverManager.getConnection(
        container.getJdbcUrl(),
        container.getUsername(),
        container.getPassword()
    );
         Statement statement = connection.createStatement()) {
      statement.execute("CREATE TABLE IF NOT EXISTS " + tableName + " (id BIGINT PRIMARY KEY)");
    }
  }

  private static SchemaToolsPort.JdbcConnection jdbc(PostgreSQLContainer<?> container) {
    return new SchemaToolsPort.JdbcConnection(
        container.getJdbcUrl(),
        container.getUsername(),
        container.getPassword()
    );
  }
}
