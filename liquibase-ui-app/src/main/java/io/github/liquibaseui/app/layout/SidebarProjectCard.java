package io.github.liquibaseui.app.layout;

import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import io.github.liquibaseui.app.presentation.GitBadgeView;
import io.github.liquibaseui.app.ui.Pill;
import java.util.Objects;

/**
 * Drawer card for the session's open project: name, folder, and the git branch and uncommitted
 * badges. The badges arrive asynchronously ({@link #showGitStatus}) after the card is shown.
 */
public class SidebarProjectCard extends Div {

  private final Span name = new Span();
  private final Span path = new Span();
  private final Pill branch = new Pill("");
  private final Pill uncommitted = new Pill("", Pill.Kind.WARNING);

  public SidebarProjectCard() {
    setId("project-card");
    addClassName("lbui-project-card");
    Span section = new Span(getTranslation("shell.projectSection"));
    section.addClassName("lbui-sidebar-section-title");
    name.setId("project-card-name");
    name.addClassName("lbui-project-card-name");
    path.setId("project-card-path");
    path.addClassName("lbui-project-card-path");
    branch.setId("project-card-branch");
    uncommitted.setId("project-card-uncommitted");
    Div badges = new Div(branch, uncommitted);
    badges.addClassName("lbui-project-card-badges");
    Div body = new Div(name, path, badges);
    body.addClassName("lbui-project-card-body");
    add(section, body);
    showNoProject();
  }

  public void showNoProject() {
    name.setText(getTranslation("shell.noProjectOpen"));
    path.setText("");
    path.setVisible(false);
    showGitStatus(GitBadgeView.none());
  }

  /** Shows the project; the git badges stay hidden until {@link #showGitStatus} is called. */
  public void showProject(String projectName, String displayPath) {
    name.setText(Objects.requireNonNull(projectName, "projectName is required"));
    path.setText(Objects.requireNonNull(displayPath, "displayPath is required"));
    path.setVisible(!displayPath.isEmpty());
    showGitStatus(GitBadgeView.none());
  }

  public void showGitStatus(GitBadgeView status) {
    Objects.requireNonNull(status, "status is required");
    branch.setText(status.branch());
    branch.setVisible(status.branchVisible());
    uncommitted.setText(getTranslation("shell.uncommittedBadge", status.uncommittedCount()));
    uncommitted.setVisible(status.uncommittedVisible());
  }
}
