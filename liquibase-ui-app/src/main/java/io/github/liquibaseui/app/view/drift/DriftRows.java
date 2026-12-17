package io.github.liquibaseui.app.view.drift;

import io.github.liquibaseui.core.port.DriftDetectionPort.DriftItem;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/**
 * Splits the engine's drift items ({@code <KIND>_<TYPE>}, e.g. {@code MISSING_TABLE}) into a change
 * kind and an object type the report grid can translate. Anything else (the engine's
 * {@code DRIFT}/{@code schema} fallback, a type Liquibase adds later) keeps its raw text, so no
 * {@code drift.type.*} key is looked up that does not exist.
 */
final class DriftRows {

  /** Object types the schema diff compares; each has a {@code drift.type.<TYPE>} key. */
  static final Set<String> KNOWN_TYPES = Set.of(
      "TABLE", "VIEW", "COLUMN", "INDEX", "FOREIGN_KEY", "PRIMARY_KEY", "UNIQUE_CONSTRAINT", "SEQUENCE");

  enum Kind { MISSING, UNEXPECTED, CHANGED, OTHER }

  /**
   * One report row. {@code typeKey} is the {@code drift.type.*} key, or null when {@code rawType}
   * must be shown as is.
   */
  record Row(Kind kind, String typeKey, String rawType, String objectName, String detail) {

    Row {
      Objects.requireNonNull(kind, "kind is required");
      Objects.requireNonNull(rawType, "rawType is required");
      Objects.requireNonNull(objectName, "objectName is required");
      Objects.requireNonNull(detail, "detail is required");
    }
  }

  private DriftRows() {
  }

  static List<Row> of(List<DriftItem> items) {
    return items.stream().map(DriftRows::row).toList();
  }

  static Row row(DriftItem item) {
    String objectType = item.objectType().toUpperCase(Locale.ROOT);
    int separator = objectType.indexOf('_');
    Kind kind = separator > 0 ? kind(objectType.substring(0, separator)) : Kind.OTHER;
    if (kind == Kind.OTHER) {
      return new Row(Kind.OTHER, null, item.objectType(), item.objectName(), item.detail());
    }
    String type = objectType.substring(separator + 1);
    String typeKey = KNOWN_TYPES.contains(type) ? "drift.type." + type : null;
    return new Row(kind, typeKey, type, item.objectName(), item.detail());
  }

  private static Kind kind(String value) {
    for (Kind kind : Kind.values()) {
      if (kind != Kind.OTHER && kind.name().equals(value)) {
        return kind;
      }
    }
    return Kind.OTHER;
  }
}
