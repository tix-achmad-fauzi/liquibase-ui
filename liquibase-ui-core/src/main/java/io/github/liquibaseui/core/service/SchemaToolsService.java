package io.github.liquibaseui.core.service;

import io.github.liquibaseui.core.port.SchemaToolsPort;
import java.nio.file.Path;
import java.util.Objects;

public class SchemaToolsService {

  private final SchemaToolsPort schemaToolsPort;

  public SchemaToolsService(SchemaToolsPort schemaToolsPort) {
    this.schemaToolsPort = Objects.requireNonNull(schemaToolsPort, "schemaToolsPort is required");
  }

  public SchemaToolsPort.SchemaDiffResult diff(SchemaToolsPort.SchemaDiffRequest request) {
    Objects.requireNonNull(request, "request is required");
    return schemaToolsPort.diff(request);
  }

  public SchemaToolsPort.GenerateChangelogPlan planGenerateChangelog(SchemaToolsPort.GenerateChangelogRequest request) {
    Objects.requireNonNull(request, "request is required");
    assertOutputPathWithinProjectRoot(request.projectRoot(), request.outputPath());
    return schemaToolsPort.planGenerateChangelog(request);
  }

  public SchemaToolsPort.GenerateChangelogResult generateChangelog(SchemaToolsPort.GenerateChangelogRequest request) {
    Objects.requireNonNull(request, "request is required");
    Path outputPath = request.outputPath().toAbsolutePath().normalize();
    if (outputPath.isAbsolute() && outputPath.getNameCount() == 0) {
      throw new IllegalArgumentException("outputPath must not be filesystem root");
    }
    assertOutputPathWithinProjectRoot(request.projectRoot(), request.outputPath());
    return schemaToolsPort.generateChangelog(request);
  }

  private static void assertOutputPathWithinProjectRoot(Path projectRoot, Path outputPath) {
    Objects.requireNonNull(projectRoot, "projectRoot is required");
    Objects.requireNonNull(outputPath, "outputPath is required");
    Path normalizedProjectRoot = projectRoot.toAbsolutePath().normalize();
    Path normalizedOutput = outputPath.isAbsolute()
        ? outputPath.toAbsolutePath().normalize()
        : normalizedProjectRoot.resolve(outputPath).normalize();
    if (!normalizedOutput.startsWith(normalizedProjectRoot)) {
      throw new IllegalArgumentException("outputPath must stay inside project root");
    }
  }
}
