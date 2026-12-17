package io.github.liquibaseui.app.presentation;

/** One audit event flattened to display/export strings. {@code actor} is the acting user. */
public record AuditRowView(
    String timestamp,
    String actor,
    String project,
    String environment,
    String connection,
    String operation,
    String changesetsAffected,
    String generatedSql,
    String outcome,
    String overrideReason,
    String message
) {

  public AuditRowView {
    timestamp = Texts.present(timestamp, "timestamp");
    actor = Texts.present(actor, "actor");
    project = Texts.present(project, "project");
    environment = Texts.present(environment, "environment");
    connection = Texts.present(connection, "connection");
    operation = Texts.present(operation, "operation");
    changesetsAffected = Texts.present(changesetsAffected, "changesetsAffected");
    generatedSql = Texts.present(generatedSql, "generatedSql");
    outcome = Texts.present(outcome, "outcome");
    overrideReason = Texts.present(overrideReason, "overrideReason");
    message = Texts.present(message, "message");
  }
}
