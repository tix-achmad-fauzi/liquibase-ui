package io.github.liquibaseui.app.navigation;

import static io.github.liquibaseui.app.navigation.NavGroup.ENVIRONMENT;
import static io.github.liquibaseui.app.navigation.NavGroup.OPERATIONS;
import static io.github.liquibaseui.app.navigation.NavGroup.SETUP;
import static io.github.liquibaseui.app.navigation.NavGroup.WORKSPACE;
import static io.github.liquibaseui.app.navigation.NavPlacement.HEADER;
import static io.github.liquibaseui.app.navigation.NavPlacement.SIDEBAR;

import com.vaadin.flow.component.Component;
import io.github.liquibaseui.app.view.audit.AuditLogView;
import io.github.liquibaseui.app.view.authoring.AuthoringView;
import io.github.liquibaseui.app.view.changelogs.ChangelogsView;
import io.github.liquibaseui.app.view.connections.ConnectionsView;
import io.github.liquibaseui.app.view.datafixes.DataFixesView;
import io.github.liquibaseui.app.view.drift.DriftView;
import io.github.liquibaseui.app.view.drivers.DriversView;
import io.github.liquibaseui.app.view.firstlaunch.FirstLaunchView;
import io.github.liquibaseui.app.view.locks.LocksView;
import io.github.liquibaseui.app.view.overview.OverviewView;
import io.github.liquibaseui.app.view.preview.PreviewView;
import io.github.liquibaseui.app.view.promote.PromoteView;
import io.github.liquibaseui.app.view.rollback.RollbackView;
import io.github.liquibaseui.app.view.schematools.SchemaToolsView;
import io.github.liquibaseui.app.view.settings.SettingsView;
import io.github.liquibaseui.core.domain.user.Role;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * The 15 {@code MainLayout} destinations in registry order: 14 in the sidebar and Schema tools in
 * the header (docs/v7/TECH.md §7.2). {@code login} and {@code setup} are outside the layout and
 * outside the registry. {@code AppArchitectureGuardrailTest} checks that each view's route, layout
 * and security annotation agree with its entry.
 */
public final class NavigationRegistry {

  private static final List<NavDestination> DESTINATIONS = List.of(
      entry("overview", WORKSPACE, SIDEBAR, OverviewView.class, null, true, "1.overview.png"),
      entry("changelogs", WORKSPACE, SIDEBAR, ChangelogsView.class, null, true, "2.changelogs.png"),
      entry("authoring", WORKSPACE, SIDEBAR, AuthoringView.class, null, true, null),
      entry("schema-tools", WORKSPACE, HEADER, SchemaToolsView.class, null, true, null),
      entry("promote", OPERATIONS, SIDEBAR, PromoteView.class, null, true, "3.promote-ddl.png"),
      entry("data-fixes", OPERATIONS, SIDEBAR, DataFixesView.class, null, true, "4.data-fixes.png"),
      entry("rollback", OPERATIONS, SIDEBAR, RollbackView.class, null, true, "5.rollback.png"),
      entry("preview", OPERATIONS, SIDEBAR, PreviewView.class, null, true, null),
      entry("connections", ENVIRONMENT, SIDEBAR, ConnectionsView.class, null, true, "6.connections.png"),
      entry("locks", ENVIRONMENT, SIDEBAR, LocksView.class, null, true, "7.locks.png"),
      entry("drift", ENVIRONMENT, SIDEBAR, DriftView.class, null, true, null),
      entry("drivers", SETUP, SIDEBAR, DriversView.class, Role.ADMIN, false, "8.drivers.png"),
      entry("audit", SETUP, SIDEBAR, AuditLogView.class, null, true, "9.auditlog.png"),
      entry("first-launch", SETUP, SIDEBAR, FirstLaunchView.class, null, false, "10.firstlaunch.png"),
      entry("settings", SETUP, SIDEBAR, SettingsView.class, null, false, null)
  );

  private NavigationRegistry() {
  }

  public static List<NavDestination> destinations() {
    return DESTINATIONS;
  }

  /** Sidebar destinations of {@code group} that {@code roles} may open, in registry order. */
  public static List<NavDestination> sidebar(NavGroup group, Set<Role> roles) {
    Objects.requireNonNull(group, "group is required");
    return DESTINATIONS.stream()
        .filter(destination -> destination.placement() == SIDEBAR)
        .filter(destination -> destination.group() == group)
        .filter(destination -> destination.visibleTo(roles))
        .toList();
  }

  /** Header destinations that {@code roles} may open, in registry order. */
  public static List<NavDestination> header(Set<Role> roles) {
    return DESTINATIONS.stream()
        .filter(destination -> destination.placement() == HEADER)
        .filter(destination -> destination.visibleTo(roles))
        .toList();
  }

  public static Optional<NavDestination> forView(Class<?> viewClass) {
    Objects.requireNonNull(viewClass, "viewClass is required");
    return DESTINATIONS.stream().filter(destination -> destination.viewClass() == viewClass).findFirst();
  }

  public static NavDestination byId(String id) {
    return DESTINATIONS.stream()
        .filter(destination -> destination.id().equals(id))
        .findFirst()
        .orElseThrow(() -> new IllegalArgumentException("Unknown destination: " + id));
  }

  private static NavDestination entry(
      String id,
      NavGroup group,
      NavPlacement placement,
      Class<? extends Component> viewClass,
      Role requiredRole,
      boolean projectScoped,
      String mockup
  ) {
    return new NavDestination(
        id,
        group,
        placement,
        "nav." + id,
        "nav." + id + ".subtitle",
        viewClass,
        Optional.ofNullable(requiredRole),
        projectScoped,
        Optional.ofNullable(mockup).map(file -> "docs/mockups/" + file)
    );
  }
}
