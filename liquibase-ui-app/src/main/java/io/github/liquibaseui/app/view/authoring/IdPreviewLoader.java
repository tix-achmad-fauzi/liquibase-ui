package io.github.liquibaseui.app.view.authoring;

import com.vaadin.flow.component.Component;
import io.github.liquibaseui.app.service.ChangelogStream;
import io.github.liquibaseui.app.service.ChangesetAuthoringService;
import io.github.liquibaseui.app.session.ProjectSession;
import io.github.liquibaseui.app.ui.BackgroundTasks;
import io.github.liquibaseui.core.domain.project.LogicalDatabase;
import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.error.ErrorCode;
import java.nio.file.Path;

/**
 * Loads the changeset id preview off the UI thread (docs/v11/PLAN.md R12, R13). The service reads
 * the stream's changesets and folder, so the work runs in {@link BackgroundTasks}. A newer request
 * cancels the one still running; the sink also drops answers for an earlier stream or title.
 */
final class IdPreviewLoader {

  /** Receives the answer: the id, or {@code unusableTitle} when the title has no usable characters. */
  @FunctionalInterface
  interface Sink {

    void accept(ChangelogStream stream, String title, String id, boolean unusableTitle);
  }

  private final Component owner;
  private final ProjectSession projectSession;
  private final BackgroundTasks backgroundTasks;
  private final ChangesetAuthoringService authoringService;
  private final Sink sink;
  private BackgroundTasks.Handle running = BackgroundTasks.Handle.NONE;

  IdPreviewLoader(Component owner, ProjectSession projectSession, BackgroundTasks backgroundTasks,
      ChangesetAuthoringService authoringService, Sink sink) {
    this.owner = owner;
    this.projectSession = projectSession;
    this.backgroundTasks = backgroundTasks;
    this.authoringService = authoringService;
    this.sink = sink;
  }

  /** Asks for the preview of {@code title} in {@code stream}, for the session's selected logical database. */
  void request(ChangelogStream stream, String title) {
    Path root = projectSession.root().orElse(null);
    LogicalDatabase database = projectSession.selectedLogicalDatabase().orElse(null);
    if (root == null || database == null) {
      return;
    }
    running.cancel();
    running = backgroundTasks.run(owner, () -> preview(root, database, stream, title),
        result -> sink.accept(stream, title, result.id(), result.unusableTitle()),
        () -> sink.accept(stream, title, null, false));
  }

  private Preview preview(Path root, LogicalDatabase database, ChangelogStream stream, String title) {
    try {
      return new Preview(authoringService.previewId(root, database, stream, title), false);
    } catch (CoreException failure) {
      if (failure.getCode() == ErrorCode.VALIDATION_FAILED) {
        return new Preview(null, true);
      }
      throw failure;
    }
  }

  private record Preview(String id, boolean unusableTitle) {
  }
}
