package io.github.liquibaseui.app.view.audit;

import com.vaadin.flow.component.html.Div;
import io.github.liquibaseui.app.presentation.AuditRowView;
import io.github.liquibaseui.app.ui.CodeBlock;
import io.github.liquibaseui.app.ui.KeyValueGrid;

/**
 * The expanded detail of one audit row (mockup 9 "▾"): who, where, what and why in a three-column
 * key/value grid, plus the generated SQL in a code block. Every value is already redacted by
 * {@code AuditExportFormatter}; empty values are shown as a dash.
 */
final class AuditDetailPanel extends Div {

  AuditDetailPanel(AuditRowView row) {
    addClassName("lbui-audit-detail");
    KeyValueGrid details = new KeyValueGrid();
    details.getContent().addClassName("lbui-kv--3");
    entry(details, "audit.detail.timestamp", row.timestamp());
    entry(details, "audit.detail.user", row.actor());
    entry(details, "audit.detail.project", row.project());
    entry(details, "audit.detail.environment", row.environment());
    entry(details, "audit.detail.connection", row.connection());
    entry(details, "audit.detail.operation", row.operation());
    entry(details, "audit.detail.outcome", getTranslation("audit.outcome." + row.outcome()));
    entry(details, "audit.detail.changesets", row.changesetsAffected());
    entry(details, "audit.detail.overrideReason", row.overrideReason());
    entry(details, "audit.detail.message", row.message());
    add(details);
    if (!row.generatedSql().isEmpty()) {
      add(new CodeBlock(row.generatedSql()));
    }
  }

  private void entry(KeyValueGrid details, String labelKey, String value) {
    details.add(getTranslation(labelKey), value.isEmpty() ? getTranslation("audit.none") : value);
  }
}
