package io.github.liquibaseui.core.port;

import io.github.liquibaseui.core.domain.project.ConnectionId;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;

/**
 * Liquibase schema tools against connections of an open project (docs/v7/TECH.md §15, Task 27).
 * Requests name connections by id only: the engine resolves them like every other operation
 * (vault credential, isolated driver, optional SSH tunnel), so no URL or password passes through
 * core or the UI.
 */
public interface SchemaToolsPort {

  /** Compares the target's schema with the reference's; read-only on both databases. */
  SchemaDiffResult diff(SchemaDiffRequest request);

  /**
   * Writes a changelog of the source's current schema to {@code request.outputPath()}, which the
   * caller has already resolved to an absolute path confined to the project root. Overwrites it.
   */
  GenerateChangelogResult generateChangelog(GenerateChangelogRequest request);

  record SchemaDiffRequest(
      ConnectionId referenceConnectionId,
      ConnectionId targetConnectionId,
      String defaultSchemaName
  ) {
    public SchemaDiffRequest {
      Objects.requireNonNull(referenceConnectionId, "referenceConnectionId is required");
      Objects.requireNonNull(targetConnectionId, "targetConnectionId is required");
      defaultSchemaName = defaultSchemaName == null || defaultSchemaName.isBlank() ? null : defaultSchemaName.trim();
    }
  }

  record SchemaDiffResult(boolean hasDifferences, String summary, List<String> lines) {
    public SchemaDiffResult {
      summary = normalized(summary, "summary");
      lines = List.copyOf(Objects.requireNonNull(lines, "lines are required"));
    }
  }

  /** {@code outputPath} is project-relative (or absolute inside the project root). */
  record GenerateChangelogRequest(ConnectionId sourceConnectionId, Path projectRoot, Path outputPath) {
    public GenerateChangelogRequest {
      Objects.requireNonNull(sourceConnectionId, "sourceConnectionId is required");
      Objects.requireNonNull(projectRoot, "projectRoot is required");
      Objects.requireNonNull(outputPath, "outputPath is required");
    }
  }

  /** What generating would do: the project-relative file and whether it already exists. */
  record GenerateChangelogPlan(Path outputPath, boolean overwritesExisting) {
    public GenerateChangelogPlan {
      Objects.requireNonNull(outputPath, "outputPath is required");
    }
  }

  record GenerateChangelogResult(Path outputPath, String message) {
    public GenerateChangelogResult {
      Objects.requireNonNull(outputPath, "outputPath is required");
      message = normalized(message, "message");
    }
  }

  private static String normalized(String value, String fieldName) {
    Objects.requireNonNull(value, fieldName + " is required");
    String normalized = value.trim();
    if (normalized.isEmpty()) {
      throw new IllegalArgumentException(fieldName + " must not be empty");
    }
    return normalized;
  }
}
