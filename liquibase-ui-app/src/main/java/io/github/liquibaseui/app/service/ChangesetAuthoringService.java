package io.github.liquibaseui.app.service;

import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.engine.liquibase.changelog.LiquibaseChangelogInspector;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Objects;
import org.springframework.stereotype.Component;

@Component
public class ChangesetAuthoringService {

  private final LiquibaseChangelogInspector changelogInspector = new LiquibaseChangelogInspector();

  public Path generateAndValidate(AuthoringRequest request) {
    Objects.requireNonNull(request, "request is required");
    Path projectRoot = request.projectRoot().toAbsolutePath().normalize();
    Path outputPath = request.outputPath().isAbsolute()
        ? request.outputPath().toAbsolutePath().normalize()
        : projectRoot.resolve(request.outputPath()).normalize();
    if (!outputPath.startsWith(projectRoot)) {
      throw new IllegalArgumentException("outputPath must stay inside project root");
    }

    String content = request.format() == AuthoringFormat.XML
        ? asXml(request)
        : asYaml(request);

    try {
      if (outputPath.getParent() != null) {
        Files.createDirectories(outputPath.getParent());
      }
      Files.writeString(
          outputPath,
          content,
          StandardOpenOption.CREATE,
          StandardOpenOption.TRUNCATE_EXISTING,
          StandardOpenOption.WRITE
      );
    } catch (IOException exception) {
      throw new IllegalStateException("Failed to write changeset file: " + outputPath, exception);
    }

    var validation = changelogInspector.validate(ConnectionId.random(), outputPath);
    if (!validation.valid()) {
      throw new IllegalStateException("Generated changelog is invalid: " + validation.message());
    }
    return outputPath;
  }

  private static String asXml(AuthoringRequest request) {
    return """
        <?xml version="1.0" encoding="UTF-8"?>
        <databaseChangeLog xmlns="http://www.liquibase.org/xml/ns/dbchangelog"
                           xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
                           xsi:schemaLocation="http://www.liquibase.org/xml/ns/dbchangelog
                           http://www.liquibase.org/xml/ns/dbchangelog/dbchangelog-4.23.xsd">
            <changeSet id="%s" author="%s">
                <comment>%s</comment>
                <sql><![CDATA[%s]]></sql>
            </changeSet>
        </databaseChangeLog>
        """.formatted(
        escapedXml(request.changesetId()),
        escapedXml(request.author()),
        escapedXml(request.comment()),
        request.sql()
    );
  }

  private static String asYaml(AuthoringRequest request) {
    String indentedSql = request.sql().replace("\n", "\n              ");
    return """
        databaseChangeLog:
          - changeSet:
              id: %s
              author: %s
              comment: %s
              changes:
                - sql:
                    sql: |
                      %s
        """.formatted(request.changesetId(), request.author(), request.comment(), indentedSql);
  }

  private static String escapedXml(String value) {
    return value
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;");
  }

  public record AuthoringRequest(
      Path projectRoot,
      Path outputPath,
      AuthoringFormat format,
      String changesetId,
      String author,
      String comment,
      String sql
  ) {
    public AuthoringRequest {
      Objects.requireNonNull(projectRoot, "projectRoot is required");
      Objects.requireNonNull(outputPath, "outputPath is required");
      Objects.requireNonNull(format, "format is required");
      changesetId = normalized(changesetId, "changesetId");
      author = normalized(author, "author");
      comment = normalized(comment, "comment");
      sql = normalized(sql, "sql");
    }
  }

  public enum AuthoringFormat {
    XML,
    YAML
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
