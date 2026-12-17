package io.github.liquibaseui.app.layout;

import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.HasDynamicTitle;
import io.github.liquibaseui.app.navigation.NavDestination;
import io.github.liquibaseui.app.navigation.NavigationRegistry;

/**
 * Temporary body for registry destinations whose screen task has not landed yet (v7 Task 13
 * decision). Each screen task replaces its stub view with the real one, which no longer extends
 * this class. Shows a translated "not built yet" line; the title comes from the registry.
 */
public abstract class PendingScreen extends VerticalLayout implements HasDynamicTitle {

  private final NavDestination destination;

  protected PendingScreen() {
    destination = NavigationRegistry.forView(getClass())
        .orElseThrow(() -> new IllegalStateException("Not a registry destination: " + getClass().getName()));
    setId("screen-" + destination.id());
    Paragraph pending = new Paragraph(getTranslation("shell.screenPending"));
    pending.setId("screen-pending");
    add(pending);
  }

  @Override
  public String getPageTitle() {
    return getTranslation("shell.pageTitle", getTranslation(destination.labelKey()));
  }
}
