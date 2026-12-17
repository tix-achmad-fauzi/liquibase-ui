package io.github.liquibaseui.app.view.authoring;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.badge.Badge;
import com.vaadin.flow.component.badge.BadgeVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.notification.NotificationVariant;
import io.github.liquibaseui.app.service.ChangelogStream;
import io.github.liquibaseui.app.service.ChangesetAuthoringService.GeneratedChangeset;
import io.github.liquibaseui.app.view.changelogs.ChangelogsView;
import io.github.liquibaseui.app.view.overview.OverviewView;
import java.nio.file.Path;

/**
 * What follows a Generate: a rejected changelog is explained in place, a written changeset leaves
 * for the page that lists its stream (docs/v12). Hidden until there is something to explain.
 */
class AuthoringResult extends Composite<Div> {

  private static final int NOTIFICATION_DURATION_MS = 5000;

  private final Paragraph text = new Paragraph();

  AuthoringResult() {
    Badge badge = new Badge(getTranslation("authoring.result.invalid"));
    badge.setId("authoring-result");
    badge.addThemeVariants(BadgeVariant.ERROR);
    text.setId("authoring-result-text");
    getContent().add(badge, text);
    setVisible(false);
  }

  /** Liquibase rejected the changelog, so {@code file} was not kept. */
  void showInvalid(String file) {
    text.setText(getTranslation("authoring.result.invalidText", file));
    setVisible(true);
  }

  /** The notification belongs to the UI, so it stays open on the page navigated to. */
  void leave(Path root, ChangelogStream stream, GeneratedChangeset generated) {
    Notification notification = new Notification(getTranslation("authoring.result.notification",
        displayPath(root, generated.file()), generated.changesetId(), displayPath(root, generated.master())),
        NOTIFICATION_DURATION_MS);
    notification.addThemeVariants(NotificationVariant.SUCCESS);
    notification.open();
    // Overview shows DDL changesets only.
    Class<? extends Component> page = stream == ChangelogStream.DDL ? OverviewView.class : ChangelogsView.class;
    getUI().ifPresent(ui -> ui.navigate(page));
  }

  private static String displayPath(Path root, Path file) {
    return (file.startsWith(root) ? root.relativize(file) : file.getFileName()).toString().replace('\\', '/');
  }
}
