package io.github.liquibaseui.app.presentation;

import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.core.port.AuditRepository;
import io.github.liquibaseui.core.security.RedactionSanitizer;
import java.time.Clock;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Maps audit events to rows and exports them as CSV or JSON.
 *
 * <p>CSV cells that start with {@code = + - @} are prefixed with {@code '} so spreadsheets do not
 * evaluate them (formula injection). Every text field goes through {@link RedactionSanitizer}
 * when the row is built, so the grid, the detail panel and both exports show the same redacted
 * values. The export columns and {@code schemaVersion v2} are unchanged from the desktop app; the
 * outcome of an {@code OPERATION_STARTED} event is {@code STARTED} (docs/v7/TECH.md §15, Task 26).
 */
public final class AuditExportFormatter {

  public static final String OUTCOME_STARTED = "STARTED";
  public static final String OUTCOME_SUCCESS = "SUCCESS";
  public static final String OUTCOME_FAILED = "FAILED";

  static final String CSV_HEADER =
      "timestamp,os_user,project,environment,connection,operation,changesets_affected,generated_sql,outcome,override_reason,message\n";
  private static final DateTimeFormatter ISO_UTC = DateTimeFormatter.ISO_OFFSET_DATE_TIME.withZone(ZoneOffset.UTC);

  private final Clock clock;

  public AuditExportFormatter(Clock clock) {
    this.clock = Objects.requireNonNull(clock, "clock is required");
  }

  /**
   * Names of a connection in the open project. They fill the project, environment and connection
   * of events that were audited without them (execution events carry only the connection id).
   */
  public record ConnectionLabel(String project, String environment, String connection) {

    public ConnectionLabel {
      project = Texts.present(project, "project");
      environment = Texts.present(environment, "environment");
      connection = Texts.present(connection, "connection");
    }
  }

  private static final ConnectionLabel NO_LABEL = new ConnectionLabel("", "", "");

  public static List<AuditRowView> toRows(List<AuditRepository.AuditEvent> events) {
    return toRows(events, Map.of());
  }

  /** Rows in the events' order; a stored name wins over the label from the project. */
  public static List<AuditRowView> toRows(
      List<AuditRepository.AuditEvent> events,
      Map<ConnectionId, ConnectionLabel> labels
  ) {
    Objects.requireNonNull(events, "events are required");
    Objects.requireNonNull(labels, "labels are required");
    return events.stream()
        .map(event -> toRow(event, labels.getOrDefault(event.connectionId(), NO_LABEL)))
        .toList();
  }

  public String toCsv(List<AuditRowView> rows) {
    Objects.requireNonNull(rows, "rows are required");
    StringBuilder builder = new StringBuilder(CSV_HEADER);
    for (AuditRowView row : rows) {
      builder.append(String.join(",",
          csvCell(row.timestamp()),
          csvCell(row.actor()),
          csvCell(row.project()),
          csvCell(row.environment()),
          csvCell(row.connection()),
          csvCell(row.operation()),
          csvCell(row.changesetsAffected()),
          csvCell(row.generatedSql()),
          csvCell(row.outcome()),
          csvCell(row.overrideReason()),
          csvCell(row.message())
      )).append('\n');
    }
    return builder.toString();
  }

  public String toJson(List<AuditRowView> rows) {
    Objects.requireNonNull(rows, "rows are required");
    StringBuilder builder = new StringBuilder()
        .append("{\"schemaVersion\":\"v2\",\"exportedAt\":\"")
        .append(ISO_UTC.format(clock.instant()))
        .append("\",\"events\":[");
    for (int index = 0; index < rows.size(); index++) {
      AuditRowView row = rows.get(index);
      if (index > 0) {
        builder.append(',');
      }
      builder.append('{')
          .append(jsonField("timestamp", row.timestamp())).append(',')
          .append(jsonField("osUser", row.actor())).append(',')
          .append(jsonField("project", row.project())).append(',')
          .append(jsonField("environment", row.environment())).append(',')
          .append(jsonField("connection", row.connection())).append(',')
          .append(jsonField("operation", row.operation())).append(',')
          .append(jsonField("changesetsAffected", row.changesetsAffected())).append(',')
          .append(jsonField("generatedSql", row.generatedSql())).append(',')
          .append(jsonField("outcome", row.outcome())).append(',')
          .append(jsonField("overrideReason", row.overrideReason())).append(',')
          .append(jsonField("message", row.message()))
          .append('}');
    }
    return builder.append("]}").toString();
  }

  private static AuditRowView toRow(AuditRepository.AuditEvent event, ConnectionLabel label) {
    String outcome = event.eventType().contains("STARTED")
        ? OUTCOME_STARTED
        : (event.success() ? OUTCOME_SUCCESS : OUTCOME_FAILED);
    return new AuditRowView(
        ISO_UTC.format(event.occurredAt()),
        redacted(event.actor()),
        redacted(orElse(event.projectName(), label.project())),
        redacted(orElse(event.environmentName(), label.environment())),
        redacted(orElse(event.connectionName(), label.connection())),
        redacted(event.operationType()),
        redacted(event.changesetsJson()),
        redacted(event.generatedSql()),
        outcome,
        redacted(event.overrideReason()),
        redacted(event.message())
    );
  }

  private static String orElse(String stored, String fallback) {
    return stored == null ? fallback : stored;
  }

  private static String redacted(String value) {
    return RedactionSanitizer.redact(Texts.nullToEmpty(value));
  }

  static String csvCell(String value) {
    String normalized = Texts.nullToEmpty(value).replace("\"", "\"\"");
    if (normalized.startsWith("=")
        || normalized.startsWith("+")
        || normalized.startsWith("-")
        || normalized.startsWith("@")) {
      normalized = "'" + normalized;
    }
    return "\"" + normalized + "\"";
  }

  private static String jsonField(String name, String value) {
    return "\"" + name + "\":\"" + jsonEscaped(value) + "\"";
  }

  /** JSON string escaping: quotes, backslashes and all control characters (SQL has newlines). */
  static String jsonEscaped(String value) {
    String text = Texts.nullToEmpty(value);
    StringBuilder escaped = new StringBuilder(text.length());
    for (int index = 0; index < text.length(); index++) {
      char character = text.charAt(index);
      switch (character) {
        case '"' -> escaped.append("\\\"");
        case '\\' -> escaped.append("\\\\");
        case '\n' -> escaped.append("\\n");
        case '\r' -> escaped.append("\\r");
        case '\t' -> escaped.append("\\t");
        default -> {
          if (character < 0x20) {
            escaped.append(String.format("\\u%04x", (int) character));
          } else {
            escaped.append(character);
          }
        }
      }
    }
    return escaped.toString();
  }
}
