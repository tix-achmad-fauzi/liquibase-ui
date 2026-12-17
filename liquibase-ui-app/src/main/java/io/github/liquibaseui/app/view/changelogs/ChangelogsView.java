package io.github.liquibaseui.app.view.changelogs;

import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.notification.NotificationVariant;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.HasDynamicTitle;
import com.vaadin.flow.router.Route;
import io.github.liquibaseui.app.layout.MainLayout;
import io.github.liquibaseui.app.navigation.NavigationRegistry;
import io.github.liquibaseui.app.service.ChangesetDeletionService;
import io.github.liquibaseui.app.service.ChangesetDeletionService.Deletion;
import io.github.liquibaseui.app.service.ChangesetDeletionService.StreamDeletability;
import io.github.liquibaseui.app.session.ProjectSession;
import io.github.liquibaseui.app.ui.BackgroundTasks;
import io.github.liquibaseui.app.ui.Toasts;
import io.github.liquibaseui.app.view.changelogs.ChangelogStream.Kind;
import io.github.liquibaseui.core.domain.changelog.ChangesetKey;
import io.github.liquibaseui.core.domain.project.LogicalDatabase;
import io.github.liquibaseui.core.domain.project.Project;
import io.github.liquibaseui.core.service.ChangelogService;
import jakarta.annotation.security.PermitAll;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Changelogs (mockup 2, FR-V7-09, AC12): the DDL (promotion-gated) and DML (free-running) changesets
 * of the selected logical database, side by side, each with its validation result. Running
 * changesets happens on Promote DDL and Data fixes; here every role may delete a changeset that has
 * not run in any environment (docs/v12). Files are parsed off the UI thread on each visit, then the
 * environments are read in a second background task, so the lists never wait for a database.
 */
@Route(value = "changelogs", layout = MainLayout.class)
@PermitAll
public class ChangelogsView extends VerticalLayout implements HasDynamicTitle {

  private final ProjectSession projectSession;
  private final BackgroundTasks backgroundTasks;
  private final ChangelogsLoader loader;
  private final ChangesetDeletionService deletionService;
  private final DeletabilityLoader deletabilityLoader;
  private final Paragraph noLogicalDatabase = new Paragraph();
  private final ChangelogCard ddl = new ChangelogCard(Kind.DDL, key -> confirmDelete(Kind.DDL, key));
  private final ChangelogCard dml = new ChangelogCard(Kind.DML, key -> confirmDelete(Kind.DML, key));
  private final Div streams = new Div(ddl, dml);
  private BackgroundTasks.Handle filesLoad = BackgroundTasks.Handle.NONE;
  private BackgroundTasks.Handle deletabilityLoad = BackgroundTasks.Handle.NONE;

  public ChangelogsView(ProjectSession projectSession, BackgroundTasks backgroundTasks, ChangelogService changelogService,
      ChangesetDeletionService deletionService) {
    this.projectSession = projectSession;
    this.backgroundTasks = backgroundTasks;
    this.loader = new ChangelogsLoader(changelogService);
    this.deletionService = deletionService;
    this.deletabilityLoader = new DeletabilityLoader(deletionService);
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
    noLogicalDatabase.setVisible(projectSession.project().isPresent()
        && projectSession.selectedLogicalDatabase().isEmpty());
    reload();
  }

  private void reload() {
    filesLoad.cancel();
    deletabilityLoad.cancel();
    Optional<Path> root = projectSession.root();
    Optional<LogicalDatabase> logicalDatabase = projectSession.selectedLogicalDatabase();
    if (root.isPresent() && logicalDatabase.isPresent()) {
      filesLoad = backgroundTasks.run(this, () -> loader.load(root.get(), logicalDatabase.get()), this::show);
    }
  }

  private void show(List<ChangelogStream> loaded) {
    ddl.show(loaded.get(0));
    dml.show(loaded.get(1));
    streams.setVisible(true);
    loadDeletability();
  }

  private void loadDeletability() {
    Path root = projectSession.root().orElseThrow();
    Project project = projectSession.project().orElseThrow();
    LogicalDatabase logicalDatabase = projectSession.selectedLogicalDatabase().orElseThrow();
    deletabilityLoad = backgroundTasks.run(this,
        () -> deletabilityLoader.load(root, project, logicalDatabase), this::showDeletability);
  }

  private void showDeletability(Map<Kind, StreamDeletability> loaded) {
    Optional.ofNullable(loaded.get(Kind.DDL)).ifPresent(ddl::showDeletability);
    Optional.ofNullable(loaded.get(Kind.DML)).ifPresent(dml::showDeletability);
  }

  /** The target is fixed when the dialog opens, so a later project change cannot redirect it. */
  private void confirmDelete(Kind kind, ChangesetKey key) {
    Path root = projectSession.root().orElseThrow();
    Project project = projectSession.project().orElseThrow();
    LogicalDatabase logicalDatabase = projectSession.selectedLogicalDatabase().orElseThrow();
    io.github.liquibaseui.app.service.ChangelogStream stream =
        io.github.liquibaseui.app.service.ChangelogStream.valueOf(kind.name());
    new DeleteChangesetDialog(key, () -> backgroundTasks.run(this,
        () -> deletionService.delete(root, project, logicalDatabase, stream, key),
        deletion -> deleted(key, deletion),
        this::reload)).open();
  }

  private void deleted(ChangesetKey key, Deletion deletion) {
    Toasts.show(getTranslation("changelogs.delete.done", key.id()), NotificationVariant.SUCCESS);
    if (!deletion.audited()) {
      Toasts.show(getTranslation("changelogs.delete.auditUnavailable"), NotificationVariant.WARNING);
    }
    reload();
  }
}
