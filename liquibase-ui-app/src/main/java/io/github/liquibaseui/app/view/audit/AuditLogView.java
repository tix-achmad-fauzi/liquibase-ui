package io.github.liquibaseui.app.view.audit;

import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.HasDynamicTitle;
import com.vaadin.flow.router.Route;
import io.github.liquibaseui.app.layout.MainLayout;
import io.github.liquibaseui.app.navigation.NavigationRegistry;
import io.github.liquibaseui.app.presentation.AuditExportFormatter;
import io.github.liquibaseui.app.presentation.AuditExportFormatter.ConnectionLabel;
import io.github.liquibaseui.app.presentation.AuditRowView;
import io.github.liquibaseui.app.session.ProjectSession;
import io.github.liquibaseui.app.ui.BackgroundTasks;
import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.core.domain.project.DatabaseConnection;
import io.github.liquibaseui.core.domain.project.Environment;
import io.github.liquibaseui.core.domain.project.EnvironmentId;
import io.github.liquibaseui.core.domain.project.LogicalDatabase;
import io.github.liquibaseui.core.domain.project.Project;
import io.github.liquibaseui.core.service.AuditService;
import jakarta.annotation.security.PermitAll;
import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Audit log (mockup 9, FR-V7-13, AC17): the latest {@link AuditLoader#WINDOW} audit events of the
 * selected logical database's connections, newest first, loaded off the request thread on open and
 * on Refresh. A row expands to its detail panel. CSV (formula-injection safe) and JSON downloads
 * export exactly the loaded rows; every value is redacted when the row is built. Every role reads
 * the audit log (FR-V7-03).
 */
@Route(value = "audit", layout = MainLayout.class)
@PermitAll
public class AuditLogView extends VerticalLayout implements HasDynamicTitle {

  private final ProjectSession projectSession;
  private final BackgroundTasks backgroundTasks;
  private final AuditLoader loader;
  private final AuditExportFormatter formatter;
  private final Paragraph emptyState = new Paragraph();
  private final Span summary = new Span();
  private final Button refresh = new Button();
  private final AuditExports exports;
  private final HorizontalLayout toolbar;
  private final AuditTable table = new AuditTable();
  private List<AuditRowView> rows = List.of();
  private BackgroundTasks.Handle loading = BackgroundTasks.Handle.NONE;

  public AuditLogView(ProjectSession projectSession, BackgroundTasks backgroundTasks, AuditService auditService, Clock clock) {
    this.projectSession = projectSession;
    this.backgroundTasks = backgroundTasks;
    this.loader = new AuditLoader(auditService);
    this.formatter = new AuditExportFormatter(clock);
    setId("screen-audit");
    addClassNames("lbui-page", "lbui-page--wide");
    setPadding(false);
    emptyState.setId("audit-empty");
    emptyState.setVisible(false);
    Span note = new Span(getTranslation("audit.note"));
    note.setId("audit-note");
    summary.setId("audit-summary");
    refresh.setId("audit-refresh");
    refresh.setText(getTranslation("audit.refresh"));
    refresh.setIcon(VaadinIcon.REFRESH.create());
    refresh.addClickListener(event -> reload());
    exports = new AuditExports(formatter, getTranslation("audit.exportCsv"), getTranslation("audit.exportJson"));
    toolbar = new HorizontalLayout(note, refresh, exports.csvLink(), exports.jsonLink());
    toolbar.setWidthFull();
    toolbar.setAlignItems(FlexComponent.Alignment.BASELINE);
    toolbar.setFlexGrow(1, note);
    showContent(false);
    add(emptyState, toolbar, summary, table);
  }

  @Override
  public String getPageTitle() {
    return getTranslation("shell.pageTitle", getTranslation(NavigationRegistry.byId("audit").labelKey()));
  }

  @Override
  protected void onAttach(AttachEvent attachEvent) {
    super.onAttach(attachEvent);
    reload();
  }

  /** Re-reads the selected logical database, then loads its events off the request thread. */
  private void reload() {
    Project project = projectSession.project().orElse(null);
    LogicalDatabase logicalDatabase = projectSession.selectedLogicalDatabase().orElse(null);
    if (project == null || logicalDatabase == null) {
      showEmpty(project == null ? null : "audit.noLogicalDatabase");
      return;
    }
    Map<ConnectionId, ConnectionLabel> labels = labels(project, logicalDatabase);
    if (labels.isEmpty()) {
      showEmpty("audit.noConnections");
      return;
    }
    emptyState.setVisible(false);
    refresh.setEnabled(false);
    loading.cancel();
    loading = backgroundTasks.run(this, () -> loader.load(labels), this::loaded, this::failed);
  }

  private static Map<ConnectionId, ConnectionLabel> labels(Project project, LogicalDatabase logicalDatabase) {
    Map<EnvironmentId, String> environments = project.environments().stream()
        .collect(Collectors.toMap(Environment::id, Environment::name));
    Map<ConnectionId, ConnectionLabel> labels = new LinkedHashMap<>();
    for (DatabaseConnection connection : project.connections()) {
      if (connection.logicalDatabaseId().equals(logicalDatabase.id())) {
        labels.put(connection.id(), new ConnectionLabel(project.name(),
            environments.getOrDefault(connection.environmentId(), ""), connection.name()));
      }
    }
    return labels;
  }

  private void loaded(AuditLoader.Result result) {
    rows = result.rows();
    table.show(rows);
    summary.setText(rows.isEmpty() ? getTranslation("audit.summary.none")
        : getTranslation(result.capped() ? "audit.summary.capped" : "audit.summary.count", rows.size()));
    exports.show(rows);
    refresh.setEnabled(true);
    showContent(true);
  }

  /** The store could not be read (already notified): keep Refresh reachable, show nothing stale. */
  private void failed() {
    showEmpty("audit.loadFailed");
    toolbar.setVisible(true);
    exports.disable();
    refresh.setEnabled(true);
  }

  /** The CSV of the loaded rows, as the CSV download serves it. */
  String csvExport() {
    return formatter.toCsv(rows);
  }

  /** The JSON of the loaded rows, as the JSON download serves it. */
  String jsonExport() {
    return formatter.toJson(rows);
  }

  private void showEmpty(String messageKey) {
    showContent(false);
    emptyState.setVisible(messageKey != null);
    if (messageKey != null) {
      emptyState.setText(getTranslation(messageKey));
    }
  }

  private void showContent(boolean visible) {
    toolbar.setVisible(visible);
    summary.setVisible(visible);
    table.setGridVisible(visible);
  }
}
