package io.github.liquibaseui.app.view.overview;

import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.HasDynamicTitle;
import com.vaadin.flow.router.Route;
import io.github.liquibaseui.app.layout.MainLayout;
import io.github.liquibaseui.app.navigation.NavigationRegistry;
import io.github.liquibaseui.app.presentation.MatrixRowView;
import io.github.liquibaseui.app.session.ProjectSession;
import io.github.liquibaseui.app.ui.BackgroundTasks;
import io.github.liquibaseui.core.domain.project.LogicalDatabase;
import io.github.liquibaseui.core.domain.project.Project;
import io.github.liquibaseui.core.service.ChangelogService;
import io.github.liquibaseui.core.service.EnvironmentService;
import io.github.liquibaseui.core.service.OverviewService;
import io.github.liquibaseui.core.service.PromotionGateService;
import io.github.liquibaseui.core.service.StatusService;
import jakarta.annotation.security.PermitAll;
import java.nio.file.Path;
import java.util.Optional;

/**
 * Environment overview (mockup 1, FR-V7-09, AC11): environment cards and the DDL changeset matrix of
 * the selected logical database, from live {@code DATABASECHANGELOG} data. The data is read off the
 * UI thread on each visit and on Refresh ({@link OverviewLoader}); an environment that cannot be read
 * shows UNAVAILABLE while the rest of the page still loads. There is no polling.
 */
@Route(value = "overview", layout = MainLayout.class)
@PermitAll
public class OverviewView extends VerticalLayout implements HasDynamicTitle {

  private final ProjectSession projectSession;
  private final BackgroundTasks backgroundTasks;
  private final OverviewLoader loader;
  private final Paragraph noLogicalDatabase = new Paragraph();
  private final Paragraph changelogFailure = new Paragraph();
  private final EnvironmentCards cards = new EnvironmentCards();
  private final CellDetail detail = new CellDetail();
  private final MatrixGrid matrix;
  private OverviewModel model;

  public OverviewView(
      ProjectSession projectSession,
      BackgroundTasks backgroundTasks,
      ChangelogService changelogService,
      StatusService statusService,
      OverviewService overviewService,
      PromotionGateService promotionGateService,
      EnvironmentService environmentService
  ) {
    this.projectSession = projectSession;
    this.backgroundTasks = backgroundTasks;
    this.loader = new OverviewLoader(changelogService, statusService, overviewService, promotionGateService,
        environmentService);
    this.matrix = new MatrixGrid(this::refresh, this::showDetail);
    setId("screen-overview");
    addClassName("lbui-page");
    setPadding(false);
    setSpacing(false);
    noLogicalDatabase.setId("overview-no-logical-database");
    noLogicalDatabase.setText(getTranslation("overview.noLogicalDatabase"));
    noLogicalDatabase.setVisible(false);
    changelogFailure.setId("overview-changelog-failure");
    changelogFailure.setVisible(false);
    add(noLogicalDatabase, changelogFailure, cards, matrix, detail);
  }

  @Override
  public String getPageTitle() {
    return getTranslation("shell.pageTitle", getTranslation(NavigationRegistry.byId("overview").labelKey()));
  }

  @Override
  protected void onAttach(AttachEvent attachEvent) {
    super.onAttach(attachEvent);
    refresh();
  }

  /** Re-reads the selected logical database's changelog and every environment's status. */
  void refresh() {
    Optional<Project> project = projectSession.project();
    Optional<Path> root = projectSession.root();
    Optional<LogicalDatabase> logicalDatabase = projectSession.selectedLogicalDatabase();
    boolean ready = project.isPresent() && root.isPresent() && logicalDatabase.isPresent();
    noLogicalDatabase.setVisible(project.isPresent() && logicalDatabase.isEmpty());
    changelogFailure.setVisible(false);
    cards.setVisible(ready);
    matrix.setVisible(ready);
    detail.hide();
    if (ready) {
      backgroundTasks.run(this, () -> loader.load(project.get(), root.get(), logicalDatabase.get()), this::show);
    }
  }

  private void show(OverviewLoader.Outcome outcome) {
    outcome.changelogFailure().ifPresent(code -> {
      changelogFailure.setText(getTranslation("overview.changelogFailure", getTranslation("error." + code.name())));
      changelogFailure.setVisible(true);
      cards.setVisible(false);
      matrix.setVisible(false);
    });
    outcome.model().ifPresent(overview -> {
      model = overview;
      cards.show(overview);
      matrix.show(overview);
    });
  }

  /** Shows one cell's details; the matrix calls it on a cell click. */
  void showDetail(MatrixRowView row, String environmentName) {
    if (model != null) {
      detail.show(model, row, environmentName);
    }
  }
}
