package io.github.liquibaseui.core.port;

import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

public interface SchemaToolsPort {

  SchemaDiffResult diff(SchemaDiffRequest request);

  GenerateChangelogPlan planGenerateChangelog(GenerateChangelogRequest request);

  GenerateChangelogResult generateChangelog(GenerateChangelogRequest request);

  record JdbcConnection(String url, String username, String password) {
    public JdbcConnection {
      url = normalized(url, "url");
      username = normalized(username, "username");
      password = password == null ? "" : password;
    }

    public Optional<String> passwordOptional() {
      return password.isBlank() ? Optional.empty() : Optional.of(password);
    }
  }

  record SchemaDiffRequest(
      JdbcConnection referenceConnection,
      JdbcConnection targetConnection,
      String defaultSchemaName
  ) {
    public SchemaDiffRequest {
      Objects.requireNonNull(referenceConnection, "referenceConnection is required");
      Objects.requireNonNull(targetConnection, "targetConnection is required");
    }
  }

  record SchemaDiffResult(boolean hasDifferences, String summary, List<String> lines) {
    public SchemaDiffResult {
      summary = normalized(summary, "summary");
      lines = List.copyOf(Objects.requireNonNull(lines, "lines are required"));
    }
  }

  record GenerateChangelogRequest(JdbcConnection sourceConnection, Path projectRoot, Path outputPath) {
    public GenerateChangelogRequest {
      Objects.requireNonNull(sourceConnection, "sourceConnection is required");
      Objects.requireNonNull(projectRoot, "projectRoot is required");
      Objects.requireNonNull(outputPath, "outputPath is required");
    }
  }

  record GenerateChangelogPlan(Path outputPath, String previewText) {
    public GenerateChangelogPlan {
      Objects.requireNonNull(outputPath, "outputPath is required");
      previewText = normalized(previewText, "previewText");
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
