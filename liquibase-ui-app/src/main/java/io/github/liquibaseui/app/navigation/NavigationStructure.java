package io.github.liquibaseui.app.navigation;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

public final class NavigationStructure {

  private static final List<NavDestination> REGISTRY = List.of(
      new NavDestination(
          Destination.OVERVIEW,
          Group.WORKSPACE,
          "overview",
          "nav.overview",
          "Release posture across environments",
          "overview-view.fxml",
          "io.github.liquibaseui.app.view.OverviewController",
          "",
          "nav-item-badge-default",
          "docs/mockups/1.overview.png"
      ),
      new NavDestination(
          Destination.CHANGELOGS,
          Group.WORKSPACE,
          "changelogs",
          "nav.changelogs",
          "DDL and DML changelog streams",
          "changelogs-view.fxml",
          "io.github.liquibaseui.app.view.ChangelogsController",
          "",
          "nav-item-badge-default",
          "docs/mockups/2.changelogs.png"
      ),
      new NavDestination(
          Destination.PROMOTE_DDL,
          Group.OPERATIONS,
          "promote-ddl",
          "nav.promoteDdl",
          "Promotion gates and execution",
          "promote-ddl-view.fxml",
          "io.github.liquibaseui.app.view.PromoteDdlController",
          "! gate 0",
          "nav-item-badge-promote",
          "docs/mockups/3.promote-ddl.png"
      ),
      new NavDestination(
          Destination.DATA_FIXES,
          Group.OPERATIONS,
          "data-fixes",
          "nav.dataFixes",
          "DML operations",
          "data-fixes-view.fxml",
          "io.github.liquibaseui.app.view.DataFixesController",
          "",
          "nav-item-badge-default",
          "docs/mockups/4.data-fixes.png"
      ),
      new NavDestination(
          Destination.ROLLBACK,
          Group.OPERATIONS,
          "rollback",
          "nav.rollback",
          "Rollback planning and execution",
          "rollback-view.fxml",
          "io.github.liquibaseui.app.view.RollbackController",
          "",
          "nav-item-badge-default",
          "docs/mockups/5.rollback.png"
      ),
      new NavDestination(
          Destination.CONNECTIONS,
          Group.ENVIRONMENT,
          "connections",
          "nav.connections",
          "Environment connection details",
          "connections-view.fxml",
          "io.github.liquibaseui.app.view.ConnectionsViewController",
          "! warn 0",
          "nav-item-badge-warning",
          "docs/mockups/6.connections.png"
      ),
      new NavDestination(
          Destination.LOCKS,
          Group.ENVIRONMENT,
          "locks",
          "nav.locks",
          "Inspect and release Liquibase locks",
          "locks-view.fxml",
          "io.github.liquibaseui.app.view.LocksController",
          "! warn 0",
          "nav-item-badge-warning",
          "docs/mockups/7.locks.png"
      ),
      new NavDestination(
          Destination.DRIVERS,
          Group.SETUP,
          "drivers",
          "nav.drivers",
          "Driver and extension inventory",
          "drivers-view.fxml",
          "io.github.liquibaseui.app.view.DriverInventoryController",
          "! warn 0",
          "nav-item-badge-warning",
          "docs/mockups/8.drivers.png"
      ),
      new NavDestination(
          Destination.AUDIT_LOG,
          Group.SETUP,
          "audit-log",
          "nav.auditLog",
          "Operation timeline and exports",
          "audit-log-view.fxml",
          "io.github.liquibaseui.app.view.AuditLogController",
          "",
          "nav-item-badge-default",
          "docs/mockups/9.auditlog.png"
      ),
      new NavDestination(
          Destination.FIRST_LAUNCH,
          Group.SETUP,
          "first-launch",
          "nav.firstLaunch",
          "no drivers, no project - the state every new user starts in.",
          "first-launch-view.fxml",
          "io.github.liquibaseui.app.view.FirstLaunchController",
          "",
          "nav-item-badge-default",
          "docs/mockups/10.firstlaunch.png"
      )
  );

  private static final Map<Destination, NavDestination> BY_DESTINATION = REGISTRY.stream()
      .collect(Collectors.toUnmodifiableMap(NavDestination::destination, value -> value));

  private NavigationStructure() {
  }

  public static List<NavDestination> destinations() {
    return REGISTRY;
  }

  public static NavDestination destination(Destination destination) {
    Objects.requireNonNull(destination, "destination is required");
    NavDestination mapped = BY_DESTINATION.get(destination);
    if (mapped == null) {
      throw new IllegalArgumentException("Unknown destination: " + destination);
    }
    return mapped;
  }

  public static Destination defaultWhenProjectClosed() {
    return Destination.FIRST_LAUNCH;
  }

  public static Destination defaultWhenProjectOpened() {
    return Destination.OVERVIEW;
  }

  public static List<Section> sections() {
    return List.of(Group.WORKSPACE, Group.OPERATIONS, Group.ENVIRONMENT, Group.SETUP).stream()
        .map(group -> new Section(
            group,
            REGISTRY.stream().filter(destination -> destination.group() == group).toList()
        ))
        .toList();
  }

  public record Section(Group group, List<NavDestination> destinations) {
    public Section {
      Objects.requireNonNull(group, "group is required");
      destinations = List.copyOf(Objects.requireNonNull(destinations, "destinations are required"));
    }
  }

  public enum Group {
    WORKSPACE("nav.workspace"),
    OPERATIONS("nav.operations"),
    ENVIRONMENT("nav.environment"),
    SETUP("nav.setup");

    private final String labelKey;

    Group(String labelKey) {
      this.labelKey = labelKey;
    }

    public String labelKey() {
      return labelKey;
    }
  }

  public record NavDestination(
      Destination destination,
      Group group,
      String stableId,
      String labelKey,
      String subtitle,
      String fxmlPath,
      String controllerClass,
      String badgeBinding,
      String badgeStyleClass,
      String mockupRef
  ) {
    public NavDestination {
      Objects.requireNonNull(destination, "destination is required");
      Objects.requireNonNull(group, "group is required");
      stableId = normalized(stableId, "stableId");
      labelKey = normalized(labelKey, "labelKey");
      subtitle = normalized(subtitle, "subtitle");
      fxmlPath = normalized(fxmlPath, "fxmlPath");
      controllerClass = normalized(controllerClass, "controllerClass");
      badgeBinding = badgeBinding == null ? "" : badgeBinding.trim();
      badgeStyleClass = normalized(badgeStyleClass, "badgeStyleClass");
      mockupRef = normalized(mockupRef, "mockupRef");
    }

    private static String normalized(String value, String fieldName) {
      Objects.requireNonNull(value, fieldName + " is required");
      String normalized = value.trim();
      if (normalized.isEmpty()) {
        throw new IllegalArgumentException(fieldName + " must not be blank");
      }
      return normalized;
    }
  }

  public enum Destination {
    OVERVIEW,
    CHANGELOGS,
    PROMOTE_DDL,
    DATA_FIXES,
    ROLLBACK,
    CONNECTIONS,
    LOCKS,
    DRIVERS,
    AUDIT_LOG,
    FIRST_LAUNCH
  }
}
