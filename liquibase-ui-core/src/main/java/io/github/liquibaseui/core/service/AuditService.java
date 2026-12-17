package io.github.liquibaseui.core.service;

import io.github.liquibaseui.core.domain.changelog.ChangesetKey;
import io.github.liquibaseui.core.domain.operation.OperationId;
import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.core.domain.project.DatabaseConnection;
import io.github.liquibaseui.core.domain.project.Environment;
import io.github.liquibaseui.core.domain.project.LogicalDatabase;
import io.github.liquibaseui.core.domain.project.Project;
import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.error.ErrorCode;
import io.github.liquibaseui.core.port.AuditRepository;
import io.github.liquibaseui.core.port.ClockPort;
import io.github.liquibaseui.core.port.OsUserProvider;
import io.github.liquibaseui.core.security.RedactionSanitizer;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Objects;

public class AuditService {

  private static final DateTimeFormatter ISO_UTC = DateTimeFormatter.ISO_OFFSET_DATE_TIME.withZone(ZoneOffset.UTC);

  private static final String CHANGESET_DELETED = "CHANGESET_DELETED";
  private static final String CHANGESET_DELETE = "CHANGESET_DELETE";

  private final AuditRepository auditRepository;
  private final ClockPort clockPort;
  private final OsUserProvider osUserProvider;

  public AuditService(AuditRepository auditRepository, ClockPort clockPort, OsUserProvider osUserProvider) {
    this.auditRepository = Objects.requireNonNull(auditRepository, "auditRepository is required");
    this.clockPort = Objects.requireNonNull(clockPort, "clockPort is required");
    this.osUserProvider = Objects.requireNonNull(osUserProvider, "osUserProvider is required");
  }

  /**
   * Records one attempt to delete a pending changeset, once per connection of the logical database,
   * because the audit log is read per connection (docs/v12/PLAN.md, Assumption 10). The events share
   * one operation id and are numbered by sequence, which keeps them unique in the store. A logical
   * database with no connections records nothing.
   *
   * @param file    the changeset file, relative to the project root
   * @param master  the master changelog, relative to the project root
   * @param failure why nothing was deleted, or {@code null} when the changeset was deleted
   * @throws CoreException {@code AUDIT_UNAVAILABLE} when an event cannot be written
   */
  public void recordChangesetDeletion(Project project, LogicalDatabase logicalDatabase, ChangesetKey key,
      Path file, Path master, ErrorCode failure) {
    Objects.requireNonNull(project, "project is required");
    Objects.requireNonNull(logicalDatabase, "logicalDatabase is required");
    Objects.requireNonNull(key, "key is required");
    Objects.requireNonNull(file, "file is required");
    Objects.requireNonNull(master, "master is required");
    List<DatabaseConnection> connections = project.connections().stream()
        .filter(connection -> connection.logicalDatabaseId().equals(logicalDatabase.id()))
        .toList();
    String message = RedactionSanitizer.redact((failure == null ? "Deleted" : "Could not delete")
        + " changeset " + key.id() + " by " + key.author() + " (" + file + ") from " + master);
    String changesets = "[{\"id\":\"" + escaped(key.id())
        + "\",\"author\":\"" + escaped(key.author())
        + "\",\"path\":\"" + escaped(key.path().toString()) + "\"}]";
    OperationId operationId = OperationId.random();
    Instant occurredAt = clockPort.now();
    String actor = osUserProvider.currentUser();
    for (int sequence = 0; sequence < connections.size(); sequence++) {
      DatabaseConnection connection = connections.get(sequence);
      append(new AuditRepository.AuditEvent(
          operationId,
          connection.id(),
          CHANGESET_DELETED,
          failure == null,
          message,
          occurredAt,
          actor,
          sequence,
          project.id().value().toString(),
          project.name(),
          connection.environmentId().value().toString(),
          environmentName(project, connection),
          connection.name(),
          logicalDatabase.id().value().toString(),
          CHANGESET_DELETE,
          changesets,
          null,
          null,
          failure == null ? null : failure.name(),
          null,
          null,
          null,
          null,
          null,
          null,
          null
      ));
    }
  }

  private void append(AuditRepository.AuditEvent event) {
    try {
      auditRepository.append(event);
    } catch (RuntimeException exception) {
      throw new CoreException(ErrorCode.AUDIT_UNAVAILABLE, "The audit event could not be written", exception);
    }
  }

  private static String environmentName(Project project, DatabaseConnection connection) {
    return project.environments().stream()
        .filter(environment -> environment.id().equals(connection.environmentId()))
        .map(Environment::name)
        .findFirst()
        .orElse(null);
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
