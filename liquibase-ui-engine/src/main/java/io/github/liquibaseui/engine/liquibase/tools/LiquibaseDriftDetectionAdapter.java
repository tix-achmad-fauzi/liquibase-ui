package io.github.liquibaseui.engine.liquibase.tools;

import io.github.liquibaseui.core.port.DriftDetectionPort;
import io.github.liquibaseui.core.port.SchemaToolsPort;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class LiquibaseDriftDetectionAdapter implements DriftDetectionPort {

  private static final Pattern DRIFT_LINE_PATTERN = Pattern.compile("^(Missing|Unexpected|Changed)\\s+([^:]+):\\s*(.*)$");

  private final SchemaToolsPort schemaToolsPort;

  public LiquibaseDriftDetectionAdapter() {
    this(new LiquibaseSchemaToolsAdapter());
  }

  public LiquibaseDriftDetectionAdapter(SchemaToolsPort schemaToolsPort) {
    this.schemaToolsPort = Objects.requireNonNull(schemaToolsPort, "schemaToolsPort is required");
  }

  @Override
  public DriftReport detect(DriftRequest request) {
    Objects.requireNonNull(request, "request is required");
    SchemaToolsPort.SchemaDiffResult diffResult = schemaToolsPort.diff(new SchemaToolsPort.SchemaDiffRequest(
        request.expectedConnection(),
        request.actualConnection(),
        request.defaultSchemaName()
    ));
    List<DriftItem> items = classify(diffResult.lines());
    if (items.isEmpty() && diffResult.hasDifferences()) {
      items = List.of(new DriftItem("DRIFT", "schema", diffResult.summary()));
    }
    String summary = diffResult.hasDifferences()
        ? "Drift detected: " + items.size() + " difference(s)"
        : "No drift detected";
    return new DriftReport(diffResult.hasDifferences(), items, summary);
  }

  private static List<DriftItem> classify(List<String> lines) {
    List<DriftItem> items = new ArrayList<>();
    for (String line : lines) {
      Matcher matcher = DRIFT_LINE_PATTERN.matcher(line.trim());
      if (!matcher.matches()) {
        continue;
      }
      String category = matcher.group(1).toUpperCase();
      String objectType = matcher.group(2).trim().toUpperCase();
      String objectName = matcher.group(3).isBlank() ? objectType.toLowerCase() : matcher.group(3).trim();
      items.add(new DriftItem(category + "_" + objectType, objectName, line.trim()));
    }
    return List.copyOf(items);
  }
}
