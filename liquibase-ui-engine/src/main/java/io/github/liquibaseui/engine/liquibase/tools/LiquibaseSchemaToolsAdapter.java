package io.github.liquibaseui.engine.liquibase.tools;

import io.github.liquibaseui.core.port.SchemaToolsPort;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import liquibase.command.CommandResults;
import liquibase.command.CommandScope;
import liquibase.command.core.DiffCommandStep;
import liquibase.command.core.GenerateChangelogCommandStep;
import liquibase.command.core.helpers.DbUrlConnectionArgumentsCommandStep;
import liquibase.command.core.helpers.ReferenceDbUrlConnectionCommandStep;
import liquibase.diff.DiffResult;
import liquibase.diff.output.report.DiffToReport;

public class LiquibaseSchemaToolsAdapter implements SchemaToolsPort {

  @Override
  public SchemaDiffResult diff(SchemaDiffRequest request) {
    Objects.requireNonNull(request, "request is required");
    try {
      CommandScope command = new CommandScope(DiffCommandStep.COMMAND_NAME);
      addReferenceConnection(command, request.referenceConnection(), request.defaultSchemaName());
      addTargetConnection(command, request.targetConnection(), request.defaultSchemaName());
      CommandResults results = command.execute();
      DiffResult diffResult = results.getResult(DiffCommandStep.DIFF_RESULT);
      String report = toReport(diffResult);
      List<String> lines = report.lines().map(String::trim).filter(value -> !value.isEmpty()).toList();
      boolean hasDifferences = !diffResult.areEqual();
      String summary = hasDifferences ? "Differences detected" : "No differences detected";
      return new SchemaDiffResult(hasDifferences, summary, lines.isEmpty() ? List.of(summary) : lines);
    } catch (Exception exception) {
      throw new IllegalStateException("Failed to generate schema diff", exception);
    }
  }

  @Override
  public GenerateChangelogPlan planGenerateChangelog(GenerateChangelogRequest request) {
    Objects.requireNonNull(request, "request is required");
    Path outputPath = resolveOutputPath(request.projectRoot(), request.outputPath());
    String preview = "Generate changelog from " + request.sourceConnection().url() + " into " + outputPath;
    return new GenerateChangelogPlan(request.outputPath(), preview);
  }

  @Override
  public GenerateChangelogResult generateChangelog(GenerateChangelogRequest request) {
    Objects.requireNonNull(request, "request is required");
    Path outputPath = resolveOutputPath(request.projectRoot(), request.outputPath());
    try {
      if (outputPath.getParent() != null) {
        Files.createDirectories(outputPath.getParent());
      }
      CommandScope command = new CommandScope(GenerateChangelogCommandStep.COMMAND_NAME);
      addTargetConnection(command, request.sourceConnection(), null);
      command.addArgumentValue(GenerateChangelogCommandStep.CHANGELOG_FILE_ARG, outputPath.toString());
      command.addArgumentValue(GenerateChangelogCommandStep.OVERWRITE_OUTPUT_FILE_ARG, true);
      command.execute();
      return new GenerateChangelogResult(request.outputPath(), "Generated changelog at " + outputPath);
    } catch (Exception exception) {
      throw new IllegalStateException("Failed to generate changelog", exception);
    }
  }

  private static void addReferenceConnection(
      CommandScope command,
      JdbcConnection connection,
      String defaultSchemaName
  ) {
    command.addArgumentValue(ReferenceDbUrlConnectionCommandStep.REFERENCE_URL_ARG, connection.url());
    command.addArgumentValue(ReferenceDbUrlConnectionCommandStep.REFERENCE_USERNAME_ARG, connection.username());
    connection.passwordOptional()
        .ifPresent(value -> command.addArgumentValue(ReferenceDbUrlConnectionCommandStep.REFERENCE_PASSWORD_ARG, value));
    if (defaultSchemaName != null && !defaultSchemaName.trim().isEmpty()) {
      command.addArgumentValue(ReferenceDbUrlConnectionCommandStep.REFERENCE_DEFAULT_SCHEMA_NAME_ARG, defaultSchemaName);
    }
  }

  private static void addTargetConnection(CommandScope command, JdbcConnection connection, String defaultSchemaName) {
    command.addArgumentValue(DbUrlConnectionArgumentsCommandStep.URL_ARG, connection.url());
    command.addArgumentValue(DbUrlConnectionArgumentsCommandStep.USERNAME_ARG, connection.username());
    connection.passwordOptional()
        .ifPresent(value -> command.addArgumentValue(DbUrlConnectionArgumentsCommandStep.PASSWORD_ARG, value));
    if (defaultSchemaName != null && !defaultSchemaName.trim().isEmpty()) {
      command.addArgumentValue(DbUrlConnectionArgumentsCommandStep.DEFAULT_SCHEMA_NAME_ARG, defaultSchemaName);
    }
  }

  private static String toReport(DiffResult diffResult) {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    try (PrintStream stream = new PrintStream(out, true, StandardCharsets.UTF_8)) {
      new DiffToReport(diffResult, stream).print();
    } catch (Exception exception) {
      throw new IllegalStateException("Failed to render diff report", exception);
    }
    return out.toString(StandardCharsets.UTF_8);
  }

  private static Path resolveOutputPath(Path projectRoot, Path outputPath) {
    Path normalizedProjectRoot = projectRoot.toAbsolutePath().normalize();
    return outputPath.isAbsolute()
        ? outputPath.toAbsolutePath().normalize()
        : normalizedProjectRoot.resolve(outputPath).normalize();
  }
}
