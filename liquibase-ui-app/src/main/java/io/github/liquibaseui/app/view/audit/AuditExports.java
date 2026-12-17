package io.github.liquibaseui.app.view.audit;

import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.server.streams.DownloadHandler;
import com.vaadin.flow.server.streams.DownloadResponse;
import io.github.liquibaseui.app.presentation.AuditExportFormatter;
import io.github.liquibaseui.app.presentation.AuditRowView;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.function.Supplier;

/** The CSV and JSON download links; each serves exactly the rows that were loaded when it was set. */
final class AuditExports {

  static final String CSV_FILE = "liquibase-ui-audit.csv";
  static final String JSON_FILE = "liquibase-ui-audit.json";

  private final AuditExportFormatter formatter;
  private final Anchor csv = new Anchor();
  private final Anchor json = new Anchor();

  AuditExports(AuditExportFormatter formatter, String csvLabel, String jsonLabel) {
    this.formatter = formatter;
    csv.setId("audit-export-csv");
    csv.setText(csvLabel);
    json.setId("audit-export-json");
    json.setText(jsonLabel);
    csv.addClassName("lbui-export-link");
    json.addClassName("lbui-export-link");
  }

  Anchor csvLink() {
    return csv;
  }

  Anchor jsonLink() {
    return json;
  }

  void show(List<AuditRowView> rows) {
    List<AuditRowView> snapshot = List.copyOf(rows);
    csv.setHref(download(CSV_FILE, "text/csv", () -> formatter.toCsv(snapshot)));
    json.setHref(download(JSON_FILE, "application/json", () -> formatter.toJson(snapshot)));
    csv.setEnabled(!snapshot.isEmpty());
    json.setEnabled(!snapshot.isEmpty());
  }

  void disable() {
    csv.setEnabled(false);
    json.setEnabled(false);
  }

  private static DownloadHandler download(String fileName, String contentType, Supplier<String> content) {
    return DownloadHandler.fromInputStream(event -> {
      byte[] bytes = content.get().getBytes(StandardCharsets.UTF_8);
      return new DownloadResponse(new ByteArrayInputStream(bytes), fileName, contentType, bytes.length);
    });
  }
}
