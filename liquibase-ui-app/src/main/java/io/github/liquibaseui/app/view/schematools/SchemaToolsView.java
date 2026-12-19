package io.github.liquibaseui.app.view.schematools;

import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.HasDynamicTitle;
import com.vaadin.flow.router.Route;
import io.github.liquibaseui.app.layout.MainLayout;
import io.github.liquibaseui.app.navigation.NavigationRegistry;
import io.github.liquibaseui.app.session.ProjectSession;
import io.github.liquibaseui.app.ui.BackgroundTasks;
import io.github.liquibaseui.core.domain.project.DatabaseConnection;
import io.github.liquibaseui.core.domain.project.Project;
import io.github.liquibaseui.core.service.SchemaToolsService;
import jakarta.annotation.security.PermitAll;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;

/**
 * Schema tools (header entry, FR-17, AC20): schema diff and generate-changelog over the open
 * project's JDBC connections, through {@link SchemaToolsService}. Connections are chosen from the
 * project (credentials from the vault, never typed); generated changelogs stay inside the project
 * root; generating is planned first. Every role may use the tools (FR-V7-03).
 */
@Route(value = "schema-tools", layout = MainLayout.class)
@PermitAll
public class SchemaToolsView extends VerticalLayout implements HasDynamicTitle {

  private final ProjectSession projectSession;
  private final Paragraph emptyState = new Paragraph();
  private final SchemaDiffPanel diffPanel;
  private final GenerateChangelogPanel generatePanel;

  public SchemaToolsView(ProjectSession projectSession, BackgroundTasks backgroundTasks, SchemaToolsService schemaToolsService) {
    this.projectSession = projectSession;
    setId("screen-schema-tools");
    emptyState.setId("schema-tools-empty");
    emptyState.setText(getTranslation("schema.noConnections"));
    diffPanel = new SchemaDiffPanel(backgroundTasks, schemaToolsService);
    generatePanel = new GenerateChangelogPanel(backgroundTasks, schemaToolsService);
    addClassNames("lbui-page", "lbui-page--narrow");
    setPadding(false);
    setSpacing(false);
    add(emptyState, diffPanel, generatePanel);
  }

  @Override
  public String getPageTitle() {
    return getTranslation("shell.pageTitle", getTranslation(NavigationRegistry.byId("schema-tools").labelKey()));
  }

  @Override
  protected void onAttach(AttachEvent attachEvent) {
    super.onAttach(attachEvent);
    Project project = projectSession.project().orElse(null);
    Path root = projectSession.root().orElse(null);
    List<DatabaseConnection> connections = project == null || root == null ? List.of() : project.connections().stream()
        .filter(connection -> connection.engine().capabilities().supportsJdbc())
        .sorted(Comparator.comparing(DatabaseConnection::name))
        .toList();
    boolean usable = !connections.isEmpty();
    emptyState.setVisible(!usable);
    diffPanel.setVisible(usable);
    generatePanel.setVisible(usable);
    diffPanel.setConnections(connections);
    generatePanel.setProject(root, connections);
  }
}
