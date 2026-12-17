package io.github.liquibaseui.app.view.changelogs;

import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.HasDynamicTitle;
import com.vaadin.flow.router.Route;
import io.github.liquibaseui.app.layout.MainLayout;
import io.github.liquibaseui.app.navigation.NavigationRegistry;
import io.github.liquibaseui.app.session.ProjectSession;
import io.github.liquibaseui.app.ui.BackgroundTasks;
import io.github.liquibaseui.app.view.changelogs.ChangelogStream.Kind;
import io.github.liquibaseui.core.domain.project.LogicalDatabase;
import io.github.liquibaseui.core.service.ChangelogService;
import jakarta.annotation.security.PermitAll;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

/**
 * Changelogs (mockup 2, FR-V7-09, AC12): the DDL (promotion-gated) and DML (free-running) changesets
 * of the selected logical database, side by side, each with its validation result. Read-only for
 * every role: running changesets happens on Promote DDL and Data fixes. Files are parsed off the UI
 * thread on each visit.
 */
@Route(value = "changelogs", layout = MainLayout.class)
@PermitAll
public class ChangelogsView extends VerticalLayout implements HasDynamicTitle {

  private final ProjectSession projectSession;
  private final BackgroundTasks backgroundTasks;
  private final ChangelogsLoader loader;
  private final Paragraph noLogicalDatabase = new Paragraph();
  private final ChangelogCard ddl = new ChangelogCard(Kind.DDL);
  private final ChangelogCard dml = new ChangelogCard(Kind.DML);
  private final Div streams = new Div(ddl, dml);

  public ChangelogsView(ProjectSession projectSession, BackgroundTasks backgroundTasks, ChangelogService changelogService) {
    this.projectSession = projectSession;
    this.backgroundTasks = backgroundTasks;
    this.loader = new ChangelogsLoader(changelogService);
    setId("screen-changelogs");
    addClassName("lbui-page");
    setPadding(false);
    setSpacing(false);
    noLogicalDatabase.setId("changelogs-no-logical-database");
    noLogicalDatabase.setText(getTranslation("changelogs.noLogicalDatabase"));
    noLogicalDatabase.setVisible(false);
    streams.addClassName("lbui-two-col");
    streams.setVisible(false);
    add(noLogicalDatabase, streams);
  }

  @Override
  public String getPageTitle() {
    return getTranslation("shell.pageTitle", getTranslation(NavigationRegistry.byId("changelogs").labelKey()));
  }

  @Override
  protected void onAttach(AttachEvent attachEvent) {
    super.onAttach(attachEvent);
    Optional<Path> root = projectSession.root();
    Optional<LogicalDatabase> logicalDatabase = projectSession.selectedLogicalDatabase();
    noLogicalDatabase.setVisible(projectSession.project().isPresent() && logicalDatabase.isEmpty());
    if (root.isPresent() && logicalDatabase.isPresent()) {
      backgroundTasks.run(this, () -> loader.load(root.get(), logicalDatabase.get()), this::show);
    }
  }

  private void show(List<ChangelogStream> loaded) {
    ddl.show(loaded.get(0));
    dml.show(loaded.get(1));
    streams.setVisible(true);
  }
}
