package io.github.liquibaseui.app.ui;

import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.NotificationVariant;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.server.streams.DownloadHandler;
import com.vaadin.flow.server.streams.DownloadResponse;
import io.github.liquibaseui.core.domain.operation.OperationPlan;
import io.github.liquibaseui.core.security.RedactionSanitizer;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;

/**
 * The SQL part of the preview panel: title, fingerprint line, the redacted SQL and its Copy and
 * Download actions. It only ever holds the redacted text.
 */
class PreviewSqlSection extends Composite<VerticalLayout> {

  private static final String DOWNLOAD_CONTENT_TYPE = "application/sql";

  private final Paragraph meta = new Paragraph();
  private final TextArea sql = new TextArea();
  private final Button copy = new Button();
  private final Anchor download = new Anchor();
  private String redactedSql = "";

  PreviewSqlSection() {
    VerticalLayout content = getContent();
    content.setPadding(false);
    content.setSpacing(false);
    content.addClassName("lbui-preview-sql");
    meta.setId("preview-meta");
    meta.addClassNames("lbui-text-tertiary", "lbui-mono");
    sql.setId("preview-sql");
    sql.setLabel(getTranslation("preview.sql.label"));
    sql.setReadOnly(true);
    sql.setWidthFull();
    sql.setMinRows(8);
    sql.setMaxRows(24);
    sql.addClassName("lbui-mono");
    copy.setId("preview-copy");
    copy.setText(getTranslation("preview.copy"));
    copy.setIcon(VaadinIcon.COPY.create());
    copy.addClickListener(event -> copySql());
    download.setId("preview-download");
    download.setText(getTranslation("preview.download"));
    HorizontalLayout actions = new HorizontalLayout(copy, download);
    actions.setAlignItems(FlexComponent.Alignment.BASELINE);
    actions.addClassName("lbui-preview-sql-actions");
    content.add(new H3(getTranslation("preview.title")), meta, sql, actions);
    clear();
  }

  /** Shows the plan's SQL, redacted, with its fingerprint and expiry, and enables Copy and Download. */
  void show(OperationPlan plan) {
    redactedSql = RedactionSanitizer.redact(plan.previewSql());
    sql.setValue(redactedSql);
    meta.setText(getTranslation("preview.meta", plan.fingerprint(), format(plan.expiresAt())));
    meta.setVisible(true);
    byte[] bytes = redactedSql.getBytes(StandardCharsets.UTF_8);
    String fileName = "liquibase-ui-preview-" + plan.id().value() + ".sql";
    download.setHref(DownloadHandler.fromInputStream(event ->
        new DownloadResponse(new ByteArrayInputStream(bytes), fileName, DOWNLOAD_CONTENT_TYPE, bytes.length)));
    copy.setEnabled(true);
    download.setVisible(true);
  }

  void clear() {
    redactedSql = "";
    sql.clear();
    meta.setText("");
    meta.setVisible(false);
    download.removeHref();
    download.setVisible(false);
    copy.setEnabled(false);
  }

  /** The SQL as shown, copied and downloaded (redacted). */
  String shownSql() {
    return redactedSql;
  }

  private void copySql() {
    if (redactedSql.isEmpty()) {
      return;
    }
    getUI().ifPresent(ui -> ui.getPage()
        .executeJs("return navigator.clipboard.writeText($0)", redactedSql)
        .then(ignored -> Toasts.show(getTranslation("preview.copied"), NotificationVariant.SUCCESS),
            error -> Toasts.show(getTranslation("preview.copyFailed"), NotificationVariant.WARNING)));
  }

  private String format(Instant instant) {
    return DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM)
        .withLocale(getLocale())
        .withZone(ZoneId.systemDefault())
        .format(instant);
  }
}
