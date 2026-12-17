package io.github.liquibaseui.engine.liquibase.tools;

import io.github.liquibaseui.core.port.SchemaToolsPort;
import io.github.liquibaseui.core.security.RedactionSanitizer;
import io.github.liquibaseui.engine.runtime.LiquibaseConnectionRuntime;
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
import liquibase.command.core.helpers.PreCompareCommandStep;
import liquibase.command.core.helpers.ReferenceDbUrlConnectionCommandStep;
import liquibase.database.Database;
import liquibase.diff.DiffResult;
import liquibase.diff.output.report.DiffToReport;

/**
 * Liquibase {@code diff} and {@code generate-changelog} against project connections
 * (docs/v7/TECH.md §15, Task 27). Each connection is opened through
 * {@link LiquibaseConnectionRuntime}: vault credential, isolated driver via
 * {@code Driver.connect()}, optional SSH tunnel, typed and redacted failures. The open
 * {@link Database}s are handed to the commands, so Liquibase never opens a URL itself. Both commands
 * only read the databases; neither touches the tracking tables.
 */
public class LiquibaseSchemaToolsAdapter implements SchemaToolsPort {

  /**
   * Schema object types compared by diff. The catalog (the database name) is left out: environments
   * usually have different database names, which is not schema drift.
   */
  static final String DIFF_TYPES = "tables,views,columns,indexes,foreignkeys,primarykeys,uniqueconstraints,sequences";

  private final LiquibaseConnectionRuntime runtime;

  public LiquibaseSchemaToolsAdapter(LiquibaseConnectionRuntime runtime) {
    this.runtime = Objects.requireNonNull(runtime, "runtime is required");
  }

  @Override
  public SchemaDiffResult diff(SchemaDiffRequest request) {
    Objects.requireNonNull(request, "request is required");
    return runtime.withDatabase(request.referenceConnectionId(), reference ->
        runtime.withDatabase(request.targetConnectionId(), target ->
            diff(reference.database(), target.database(), request.defaultSchemaName())));
  }

  @Override
  public GenerateChangelogResult generateChangelog(GenerateChangelogRequest request) {
    Objects.requireNonNull(request, "request is required");
    Path outputPath = request.outputPath();
    if (!outputPath.isAbsolute()) {
      throw new IllegalArgumentException("outputPath must be resolved by SchemaToolsService");
    }
    return runtime.withDatabase(request.sourceConnectionId(), source -> {
      if (outputPath.getParent() != null) {
        Files.createDirectories(outputPath.getParent());
      }
      new CommandScope(GenerateChangelogCommandStep.COMMAND_NAME)
          .addArgumentValue(DbUrlConnectionArgumentsCommandStep.DATABASE_ARG, source.database())
          .addArgumentValue(GenerateChangelogCommandStep.CHANGELOG_FILE_ARG, outputPath.toString())
          .addArgumentValue(GenerateChangelogCommandStep.OVERWRITE_OUTPUT_FILE_ARG, true)
          .execute();
      return new GenerateChangelogResult(outputPath, "Generated changelog from " + source.connection().name());
    });
  }

  private static SchemaDiffResult diff(Database reference, Database target, String defaultSchemaName) throws Exception {
    if (defaultSchemaName != null) {
      reference.setDefaultSchemaName(defaultSchemaName);
      target.setDefaultSchemaName(defaultSchemaName);
    }
    CommandResults results = new CommandScope(DiffCommandStep.COMMAND_NAME)
        .addArgumentValue(ReferenceDbUrlConnectionCommandStep.REFERENCE_DATABASE_ARG, reference)
        .addArgumentValue(DbUrlConnectionArgumentsCommandStep.DATABASE_ARG, target)
        .addArgumentValue(PreCompareCommandStep.DIFF_TYPES_ARG, DIFF_TYPES)
        .execute();
    DiffResult diffResult = results.getResult(DiffCommandStep.DIFF_RESULT);
    List<String> lines = toReport(diffResult).lines()
        .map(String::trim)
        .filter(value -> !value.isEmpty())
        .map(RedactionSanitizer::redact)
        .toList();
    boolean hasDifferences = !diffResult.areEqual();
    String summary = hasDifferences ? "Differences detected" : "No differences detected";
    return new SchemaDiffResult(hasDifferences, summary, lines.isEmpty() ? List.of(summary) : lines);
  }

  private static String toReport(DiffResult diffResult) throws Exception {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    try (PrintStream stream = new PrintStream(out, true, StandardCharsets.UTF_8)) {
      new DiffToReport(diffResult, stream).print();
    }
    return out.toString(StandardCharsets.UTF_8);
  }
}
