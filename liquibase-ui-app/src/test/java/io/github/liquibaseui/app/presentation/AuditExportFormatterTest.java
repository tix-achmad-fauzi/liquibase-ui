package io.github.liquibaseui.app.presentation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.liquibaseui.core.domain.operation.OperationId;
import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.core.port.AuditRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class AuditExportFormatterTest {

  private final AuditExportFormatter formatter =
      new AuditExportFormatter(Clock.fixed(Instant.parse("2026-12-09T08:00:00Z"), ZoneOffset.UTC));

  @Test
  void export_whenEventsLoaded_outputsCsvAndJson() {
    List<AuditRowView> rows = AuditExportFormatter.toRows(List.of(event("OPERATION_SUCCEEDED", true, "SELECT 1;", "approved")));

    String csv = formatter.toCsv(rows);
    String json = formatter.toJson(rows);

    assertTrue(csv.startsWith("timestamp,os_user,project,environment,connection,operation"));
    assertTrue(csv.contains("\"DDL_PROMOTION\""));
    assertTrue(csv.contains("\"tester\""));
    assertTrue(json.contains("\"schemaVersion\":\"v2\""));
    assertTrue(json.contains("\"exportedAt\":\"2026-12-09T08:00:00Z\""));
    assertTrue(json.contains("\"operation\":\"DDL_PROMOTION\""));
    assertTrue(json.contains("\"osUser\":\"tester\""));
  }

  @Test
  void toRows_whenOperationStarted_mapsOutcomeToStarted() {
    assertEquals("STARTED", AuditExportFormatter.toRows(List.of(event("OPERATION_STARTED", false, "", null))).getFirst().outcome());
    assertEquals("SUCCESS", AuditExportFormatter.toRows(List.of(event("OPERATION_SUCCEEDED", true, "", null))).getFirst().outcome());
    assertEquals("FAILED", AuditExportFormatter.toRows(List.of(event("OPERATION_FAILED", false, "", null))).getFirst().outcome());
  }

  @Test
  void toRows_whenOptionalFieldsNull_mapsToEmptyStrings() {
    AuditRowView row = AuditExportFormatter.toRows(List.of(event("OPERATION_SUCCEEDED", true, null, null))).getFirst();

    assertEquals("", row.generatedSql());
    assertEquals("", row.overrideReason());
  }

  @Test
  void toCsv_whenCellStartsWithFormulaCharacter_prefixesQuote() {
    List<AuditRowView> rows = AuditExportFormatter.toRows(List.of(event("OPERATION_SUCCEEDED", true, "=cmd|' /C calc'!A0", "+1")));

    String csv = formatter.toCsv(rows);

    assertTrue(csv.contains("\"'=cmd|' /C calc'!A0\""));
    assertTrue(csv.contains("\"'+1\""));
    assertEquals("\"'-x\"", AuditExportFormatter.csvCell("-x"));
    assertEquals("\"'@x\"", AuditExportFormatter.csvCell("@x"));
    assertEquals("\"say \"\"hi\"\"\"", AuditExportFormatter.csvCell("say \"hi\""));
  }

  @Test
  void toJson_whenSqlHasNewlinesQuotesAndControlCharacters_escapesThem() {
    String json = formatter.toJson(AuditExportFormatter.toRows(List.of(
        event("OPERATION_SUCCEEDED", true, "CREATE TABLE \"t\" (\n\tid INT\r\n);\u0001\\", null)
    )));

    assertTrue(json.contains("\"generatedSql\":\"CREATE TABLE \\\"t\\\" (\\n\\tid INT\\r\\n);\\u0001\\\\\""));
    assertFalse(json.contains("\n"));
  }

  @Test
  void toRows_whenTextCarriesSecrets_redactsThemForGridAndBothExports() {
    AuditRepository.AuditEvent event = new AuditRepository.AuditEvent(
        OperationId.random(), ConnectionId.random(), "OPERATION_FAILED", false,
        "connect jdbc:postgresql://admin:s3cret@db:5432/orders failed, password=hunter2",
        Instant.parse("2026-08-30T12:00:00Z"), "tester", 1, null, null, null, null, null, null,
        "DDL_UPDATE", null, "-- token: abc123\nCREATE TABLE t (id INT);", null, null, null, null,
        "approved, api_key=k-42", null, null, null, null);

    AuditRowView row = AuditExportFormatter.toRows(List.of(event)).getFirst();
    String exported = formatter.toCsv(List.of(row)) + formatter.toJson(List.of(row));

    assertEquals("connect jdbc:postgresql://***@db:5432/orders failed, password=***", row.message());
    assertTrue(row.generatedSql().startsWith("-- token=***"));
    assertEquals("approved, api_key=***", row.overrideReason());
    for (String secret : List.of("s3cret", "admin:", "hunter2", "abc123", "k-42")) {
      assertFalse(exported.contains(secret), secret);
    }
  }

  @Test
  void toRows_whenEventHasNoNames_fillsThemFromTheProjectLabels() {
    AuditRepository.AuditEvent bare = new AuditRepository.AuditEvent(
        OperationId.random(), ConnectionId.random(), "OPERATION_SUCCEEDED", true, "done",
        Instant.parse("2026-08-30T12:00:00Z"), "olivia");
    AuditRepository.AuditEvent named = event("OPERATION_SUCCEEDED", true, null, null);
    Map<ConnectionId, AuditExportFormatter.ConnectionLabel> labels = Map.of(
        bare.connectionId(), new AuditExportFormatter.ConnectionLabel("orders-service", "staging", "orders@staging"),
        named.connectionId(), new AuditExportFormatter.ConnectionLabel("other", "other", "other"));

    List<AuditRowView> rows = AuditExportFormatter.toRows(List.of(bare, named), labels);

    assertEquals("orders-service", rows.get(0).project());
    assertEquals("staging", rows.get(0).environment());
    assertEquals("orders@staging", rows.get(0).connection());
    assertEquals("project-name", rows.get(1).project(), "a stored name wins");
    assertEquals("prod", rows.get(1).environment());
    assertEquals("connection", rows.get(1).connection());
  }

  @Test
  void toJson_whenNoRows_producesEmptyEventsArray() {
    assertEquals("{\"schemaVersion\":\"v2\",\"exportedAt\":\"2026-12-09T08:00:00Z\",\"events\":[]}", formatter.toJson(List.of()));
  }

  private static AuditRepository.AuditEvent event(String eventType, boolean success, String sql, String overrideReason) {
    return new AuditRepository.AuditEvent(
        OperationId.random(),
        ConnectionId.random(),
        eventType,
        success,
        "completed",
        Instant.parse("2026-08-30T12:00:00Z"),
        "tester",
        1,
        "project-id",
        "project-name",
        "env-id",
        "prod",
        "connection",
        "logical-db",
        "DDL_PROMOTION",
        "[{\"id\":\"001\"}]",
        sql,
        "sha",
        null,
        null,
        null,
        overrideReason,
        null,
        null,
        "0.1.0",
        10L
    );
  }
}
