package io.github.liquibaseui.engine.liquibase.tools;

import io.github.liquibaseui.core.port.DriftDetectionPort;
import io.github.liquibaseui.core.port.SchemaToolsPort;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Drift detection as a schema diff of the actual connection against the expected one, read from
 * Liquibase's text diff report ({@code DiffToReport}). That report prints one section per kind and
 * object type: {@code Missing Table(s): NONE} when there is nothing, else the header alone followed
 * by one object per line; a changed object is followed by its differences
 * ({@code <field> changed from '…' to '…'}). The schema tools adapter has already trimmed and
 * redacted every line. Items carry {@code <KIND>_<TYPE>} as object type, e.g.
 * {@code MISSING_TABLE} or {@code CHANGED_PRIMARY_KEY}.
 */
public class LiquibaseDriftDetectionAdapter implements DriftDetectionPort {

  private static final Pattern SECTION_PATTERN = Pattern.compile("^(Missing|Unexpected|Changed)\\s+(.+?)(?:\\(s\\))?:\\s*(.*)$");
  private static final Pattern DIFFERENCE_PATTERN = Pattern.compile("^\\S+ changed from .*$");
  private static final String NONE = "NONE";
  private static final String SCHEMA_PREFIX = "SCHEMA:";
  private static final String CHANGED = "CHANGED";

  private final SchemaToolsPort schemaToolsPort;

  public LiquibaseDriftDetectionAdapter(SchemaToolsPort schemaToolsPort) {
    this.schemaToolsPort = Objects.requireNonNull(schemaToolsPort, "schemaToolsPort is required");
  }

  @Override
  public DriftReport detect(DriftRequest request) {
    Objects.requireNonNull(request, "request is required");
    SchemaToolsPort.SchemaDiffResult diffResult = schemaToolsPort.diff(new SchemaToolsPort.SchemaDiffRequest(
        request.expectedConnectionId(),
        request.actualConnectionId(),
        request.defaultSchemaName()
    ));
    List<DriftItem> items = diffResult.hasDifferences() ? classify(diffResult.lines()) : List.of();
    if (items.isEmpty() && diffResult.hasDifferences()) {
      items = List.of(new DriftItem("DRIFT", "schema", diffResult.summary()));
    }
    String summary = diffResult.hasDifferences()
        ? "Drift detected: " + items.size() + " difference(s)"
        : "No drift detected";
    return new DriftReport(diffResult.hasDifferences(), items, summary);
  }

  private static List<DriftItem> classify(List<String> lines) {
    Classifier classifier = new Classifier();
    for (String line : lines) {
      classifier.accept(line.trim());
    }
    return classifier.finish();
  }

  /** Walks the report line by line, remembering the current section and changed object. */
  private static final class Classifier {

    private final List<DriftItem> items = new ArrayList<>();
    private String kind;
    private String title;
    private String type;
    private String changedObject;
    private final List<String> differences = new ArrayList<>();

    void accept(String line) {
      if (line.isEmpty()) {
        return;
      }
      Matcher section = SECTION_PATTERN.matcher(line);
      if (section.matches()) {
        flushChanged();
        kind = section.group(1).toUpperCase(Locale.ROOT);
        type = section.group(2).trim().toUpperCase(Locale.ROOT).replaceAll("\\s+", "_");
        title = section.group(1) + " " + section.group(2).trim();
        String inline = section.group(3).trim();
        if (!inline.isEmpty() && !NONE.equals(inline)) {
          object(inline);
        }
        return;
      }
      if (kind == null || line.startsWith(SCHEMA_PREFIX)) {
        return;
      }
      if (CHANGED.equals(kind) && changedObject != null && DIFFERENCE_PATTERN.matcher(line).matches()) {
        differences.add(line);
        return;
      }
      object(line);
    }

    List<DriftItem> finish() {
      flushChanged();
      return List.copyOf(items);
    }

    private void object(String name) {
      flushChanged();
      if (CHANGED.equals(kind)) {
        changedObject = name;
        return;
      }
      items.add(new DriftItem(kind + "_" + type, name, title + ": " + name));
    }

    private void flushChanged() {
      if (changedObject == null) {
        return;
      }
      String detail = differences.isEmpty() ? title + ": " + changedObject : String.join("; ", differences);
      items.add(new DriftItem(kind + "_" + type, changedObject, detail));
      changedObject = null;
      differences.clear();
    }
  }
}
