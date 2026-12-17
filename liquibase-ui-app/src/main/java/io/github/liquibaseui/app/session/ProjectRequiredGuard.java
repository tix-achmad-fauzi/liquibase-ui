package io.github.liquibaseui.app.session;

import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterListener;
import com.vaadin.flow.server.ServiceInitEvent;
import com.vaadin.flow.server.VaadinServiceInitListener;
import com.vaadin.flow.spring.annotation.SpringComponent;
import io.github.liquibaseui.app.navigation.NavDestination;
import io.github.liquibaseui.app.navigation.NavigationRegistry;
import java.util.Objects;
import org.springframework.beans.factory.ObjectProvider;

/**
 * Forwards project-scoped routes to First launch while the session has no open project
 * (docs/v7/TECH.md §7.1, AC9).
 *
 * <p>A {@link VaadinServiceInitListener} that adds itself as a {@link BeforeEnterListener} to every
 * UI. A route is project-scoped when its registry entry says so; {@code login}, {@code setup} and
 * the non-project screens (Drivers, First launch, Settings) are never rerouted.
 *
 * <p>When another listener (Vaadin's navigation access control) has already forwarded or rerouted
 * the navigation, this guard leaves it alone, so an anonymous visitor still lands on the login
 * view and returns to the requested route after signing in.
 */
@SpringComponent
public class ProjectRequiredGuard implements VaadinServiceInitListener, BeforeEnterListener {

  static final String FIRST_LAUNCH = "first-launch";

  private final transient ObjectProvider<ProjectSession> projectSession;

  public ProjectRequiredGuard(ObjectProvider<ProjectSession> projectSession) {
    this.projectSession = Objects.requireNonNull(projectSession, "projectSession is required");
  }

  @Override
  public void serviceInit(ServiceInitEvent event) {
    event.getSource().addUIInitListener(uiInit -> uiInit.getUI().addBeforeEnterListener(this));
  }

  @Override
  public void beforeEnter(BeforeEnterEvent event) {
    if (event.hasForwardTarget() || event.hasRerouteTarget() || !requiresProject(event.getNavigationTarget())) {
      return;
    }
    if (!projectSession.getObject().isProjectOpen()) {
      event.forwardTo(NavigationRegistry.byId(FIRST_LAUNCH).viewClass());
    }
  }

  /** Whether {@code navigationTarget} is a registry destination that needs an open project. */
  static boolean requiresProject(Class<?> navigationTarget) {
    return navigationTarget != null
        && NavigationRegistry.forView(navigationTarget).map(NavDestination::projectScoped).orElse(false);
  }
}
