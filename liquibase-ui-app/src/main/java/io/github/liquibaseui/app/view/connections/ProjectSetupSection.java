package io.github.liquibaseui.app.view.connections;

import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.confirmdialog.ConfirmDialog;
import com.vaadin.flow.component.html.Div;
import io.github.liquibaseui.app.ui.WorkspaceFolderPicker;
import io.github.liquibaseui.core.domain.project.Environment;
import io.github.liquibaseui.core.domain.project.EnvironmentRank;
import io.github.liquibaseui.core.domain.project.LogicalDatabase;
import io.github.liquibaseui.core.domain.project.Project;
import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.service.EnvironmentService;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * The environments and logical databases of the Connections screen. Edits (ADMIN only) become a new
 * project snapshot that the screen writes. A change to the promotion order asks for confirmation
 * first ({@link EnvironmentService#reorderAffectsPromotionHistory}); changelog paths are checked to
 * stay inside the project root, following symlinks, right before the write.
 */
class ProjectSetupSection extends Composite<Div> {

  /** Writes a project snapshot through the screen; {@code beforeWrite} runs off the UI thread. */
  @FunctionalInterface
  interface ProjectWriter {
    void write(Project updated, Runnable beforeWrite);
  }

  private final EnvironmentService environmentService;
  private final Supplier<Project> project;
  private final ProjectWriter writer;
  private final Consumer<CoreException> onError;
  private final EnvironmentsPanel environmentsPanel;
  private final LogicalDatabasesPanel logicalDatabasesPanel;

  ProjectSetupSection(
      boolean editable,
      EnvironmentService environmentService,
      Supplier<Project> project,
      ProjectWriter writer,
      Consumer<CoreException> onError
  ) {
    this.environmentService = environmentService;
    this.project = project;
    this.writer = writer;
    this.onError = onError;
    this.environmentsPanel = new EnvironmentsPanel(editable, this::saveEnvironments);
    this.logicalDatabasesPanel = new LogicalDatabasesPanel(editable, this::saveLogicalDatabase);
    Div layout = getContent();
    layout.addClassName("lbui-two-col");
    layout.add(environmentsPanel, logicalDatabasesPanel);
  }

  void show(List<Environment> environmentsByRank, List<LogicalDatabase> logicalDatabases) {
    environmentsPanel.show(environmentsByRank);
    logicalDatabasesPanel.show(logicalDatabases);
  }

  private void saveEnvironments(List<Environment> proposed) {
    Project current = project.get();
    Runnable save = () -> {
      try {
        writer.write(ProjectEdits.withEnvironments(current, proposed), () -> {
        });
      } catch (CoreException exception) {
        onError.accept(exception);
      }
    };
    if (!environmentService.reorderAffectsPromotionHistory(baseline(current, proposed), proposed)) {
      save.run();
      return;
    }
    ConfirmDialog confirm = new ConfirmDialog(
        getTranslation("connections.environments.reorder.header"),
        getTranslation("connections.environments.reorder.text"),
        getTranslation("connections.environments.reorder.confirm"),
        event -> save.run());
    confirm.setId("environment-reorder-dialog");
    confirm.setCancelable(true);
    confirm.setCancelText(getTranslation("connections.cancel"));
    confirm.open();
  }

  /**
   * The current environments plus any newly proposed one ranked after all others. Appending an
   * environment at the end changes no predecessor, so only a changed order or an insertion before
   * an existing environment counts as affecting promotion history.
   */
  static List<Environment> baseline(Project current, List<Environment> proposed) {
    List<Environment> baseline = new ArrayList<>(current.environments());
    int nextRank = baseline.stream().mapToInt(environment -> environment.rank().value()).max().orElse(0);
    for (Environment environment : proposed) {
      if (current.findEnvironment(environment.id()).isEmpty()) {
        nextRank++;
        baseline.add(new Environment(environment.id(), environment.name(), new EnvironmentRank(nextRank), false));
      }
    }
    return baseline;
  }

  private void saveLogicalDatabase(LogicalDatabase logicalDatabase) {
    try {
      Project current = project.get();
      Path root = current.rootPath();
      writer.write(ProjectEdits.withLogicalDatabase(current, logicalDatabase), () -> {
        WorkspaceFolderPicker.requireInside(root, root.resolve(logicalDatabase.changelogs().ddlRoot()));
        logicalDatabase.changelogs().dmlRootOptional()
            .ifPresent(dml -> WorkspaceFolderPicker.requireInside(root, root.resolve(dml)));
      });
    } catch (CoreException exception) {
      onError.accept(exception);
    }
  }
}
