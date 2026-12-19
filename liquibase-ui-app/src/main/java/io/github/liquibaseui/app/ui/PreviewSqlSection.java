package io.github.liquibaseui.app.ui;

import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.notification.NotificationVariant;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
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
 * The SQL part of the preview panel: a heading row with the protected pill, a dashed placeholder
 * before a preview, and after it the fingerprint line, the redacted SQL in a {@link CodeBlock} and
 * small Copy SQL and Download SQL buttons. It only ever holds the redacted text.
 */
class PreviewSqlSection extends Composite<VerticalLayout> {

  private static final String DOWNLOAD_CONTENT_TYPE = "application/sql";

  private final ProtectedBadge protectedBadge = new ProtectedBadge();
  private final Div placeholder = new Div();
  private final Div shown = new Div();
  private final Paragraph meta = new Paragraph();
  private final CodeBlock code = new CodeBlock("");
  private final Button copy = new Button();
  private final Anchor download = new Anchor();
  private String redactedSql = "";

  PreviewSqlSection() {
    VerticalLayout content = getContent();
    content.setPadding(false);
    content.setSpacing(false);
    content.addClassName("lbui-preview-sql");
    Div heading = new Div(new H3(getTranslation("preview.title")), protectedBadge.getContent());
    heading.addClassName("lbui-preview-sql-heading");
    placeholder.setId("preview-sql-placeholder");
    placeholder.addClassName("lbui-sql-placeholder");
    placeholder.setText(getTranslation("preview.sql.label"));
    meta.setId("preview-meta");
    meta.addClassNames("lbui-text-tertiary", "lbui-mono");
    Span label = new Span(getTranslation("preview.sql.label"));
    label.addClassName("lbui-labelled-label");
    // The <pre> carries the id and is focusable, so keyboard users can scroll a long script.
    code.getElement().getChild(0).setAttribute("id", "preview-sql").setAttribute("tabindex", "0");
    copy.setId("preview-copy");
    copy.setText(getTranslation("preview.copy"));
    copy.addThemeVariants(ButtonVariant.SMALL);
    copy.addClassName("lbui-button--secondary-small");
    copy.addClickListener(event -> copySql());
    download.setId("preview-download");
    download.setText(getTranslation("preview.download"));
    download.addClassName("lbui-button-link");
    Div actions = new Div(copy, download);
    actions.addClassName("lbui-preview-sql-actions");
    shown.addClassName("lbui-preview-sql-shown");
    shown.add(meta, label, code, actions);
    content.add(heading, placeholder, shown);
    clear();
  }

  /** Shows or hides the tinted "Protected environment" pill in the heading. */
  void setProtected(boolean protectedEnvironment) {
    protectedBadge.getContent().setVisible(protectedEnvironment);
  }

  /** Shows the plan's SQL, redacted, with its fingerprint and expiry, and enables Copy and Download. */
  void show(OperationPlan plan) {
    redactedSql = RedactionSanitizer.redact(plan.previewSql());
    code.setCode(redactedSql);
    meta.setText(getTranslation("preview.meta", plan.fingerprint(), format(plan.expiresAt())));
    byte[] bytes = redactedSql.getBytes(StandardCharsets.UTF_8);
    String fileName = "liquibase-ui-preview-" + plan.id().value() + ".sql";
    download.setHref(DownloadHandler.fromInputStream(event ->
        new DownloadResponse(new ByteArrayInputStream(bytes), fileName, DOWNLOAD_CONTENT_TYPE, bytes.length)));
    copy.setEnabled(true);
    placeholder.setVisible(false);
    shown.setVisible(true);
  }

  void clear() {
    redactedSql = "";
    code.setCode("");
    meta.setText("");
    download.removeHref();
    copy.setEnabled(false);
    shown.setVisible(false);
    placeholder.setVisible(true);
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
