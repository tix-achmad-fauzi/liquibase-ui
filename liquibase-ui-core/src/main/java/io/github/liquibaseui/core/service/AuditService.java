package io.github.liquibaseui.core.service;

import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.core.port.AuditRepository;
import io.github.liquibaseui.core.security.RedactionSanitizer;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Objects;

public class AuditService {

  private static final DateTimeFormatter ISO_UTC = DateTimeFormatter.ISO_OFFSET_DATE_TIME.withZone(ZoneOffset.UTC);

  private final AuditRepository auditRepository;

  public AuditService(AuditRepository auditRepository) {
    this.auditRepository = Objects.requireNonNull(auditRepository, "auditRepository is required");
  }

  public List<AuditRepository.AuditEvent> findByConnection(ConnectionId connectionId, int limit) {
    return auditRepository.findByConnection(connectionId, limit);
  }

  public String exportJson(List<AuditRepository.AuditEvent> events) {
    Objects.requireNonNull(events, "events are required");
    StringBuilder builder = new StringBuilder();
    builder.append("{\"schemaVersion\":\"v2\",\"events\":[");
    for (int index = 0; index < events.size(); index++) {
      AuditRepository.AuditEvent event = events.get(index);
      if (index > 0) {
        builder.append(',');
      }
      builder.append('{')
          .append("\"eventId\":\"").append(event.eventId()).append("\",")
          .append("\"operationId\":\"").append(event.operationId().value()).append("\",")
          .append("\"eventType\":\"").append(escaped(event.eventType())).append("\",")
          .append("\"occurredAt\":\"").append(ISO_UTC.format(event.occurredAt())).append("\",")
          .append("\"actor\":\"").append(escaped(event.actor())).append("\",")
          .append("\"outcome\":\"").append(event.success() ? "SUCCESS" : "FAILED").append("\",")
          .append("\"message\":\"").append(escaped(RedactionSanitizer.redact(event.message()))).append("\"")
          .append('}');
    }
    builder.append("]}");
    return builder.toString();
  }

  public String exportCsv(List<AuditRepository.AuditEvent> events) {
    Objects.requireNonNull(events, "events are required");
    StringBuilder builder = new StringBuilder();
    builder.append("event_id,operation_id,event_type,occurred_at,actor,outcome,message\n");
    for (AuditRepository.AuditEvent event : events) {
      builder.append(safeCell(event.eventId().toString())).append(',')
          .append(safeCell(event.operationId().value().toString())).append(',')
          .append(safeCell(event.eventType())).append(',')
          .append(safeCell(ISO_UTC.format(event.occurredAt()))).append(',')
          .append(safeCell(event.actor())).append(',')
          .append(safeCell(event.success() ? "SUCCESS" : "FAILED")).append(',')
          .append(safeCell(RedactionSanitizer.redact(event.message())))
          .append('\n');
    }
    return builder.toString();
  }

  private static String safeCell(String value) {
    String normalized = value == null ? "" : value.replace("\"", "\"\"");
    if (normalized.startsWith("=") || normalized.startsWith("+") || normalized.startsWith("-")
        || normalized.startsWith("@")) {
      normalized = "'" + normalized;
    }
    return "\"" + normalized + "\"";
  }

  private static String escaped(String value) {
    if (value == null) {
      return "";
    }
    return value.replace("\\", "\\\\").replace("\"", "\\\"");
  }
}
