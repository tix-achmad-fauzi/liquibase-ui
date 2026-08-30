package io.github.liquibaseui.app.navigation;

import java.util.List;

public final class NavigationStructure {

  private NavigationStructure() {
  }

  public static List<Section> sections() {
    return List.of(
        new Section("Workspace", List.of(Destination.OVERVIEW, Destination.CHANGELOGS)),
        new Section("Operations", List.of(Destination.PROMOTE_DDL, Destination.DATA_FIXES, Destination.ROLLBACK)),
        new Section("Environment", List.of(Destination.CONNECTIONS, Destination.LOCKS)),
        new Section("Setup", List.of(Destination.DRIVERS, Destination.AUDIT_LOG, Destination.FIRST_LAUNCH))
    );
  }

  public record Section(String label, List<Destination> destinations) {
  }

  public enum Destination {
    OVERVIEW("Overview", "Release posture across environments"),
    CHANGELOGS("Changelogs", "DDL and DML changelog streams"),
    PROMOTE_DDL("Promote DDL", "Promotion gates and execution"),
    DATA_FIXES("Data fixes", "DML operations"),
    ROLLBACK("Rollback", "Rollback planning and execution"),
    CONNECTIONS("Connections", "Environment connection details"),
    LOCKS("Locks", "Inspect and release Liquibase locks"),
    DRIVERS("Drivers", "Driver and extension inventory"),
    AUDIT_LOG("Audit log", "Operation timeline and exports"),
    FIRST_LAUNCH("First launch", "no drivers, no project - the state every new user starts in.");

    private final String title;
    private final String subtitle;

    Destination(String title, String subtitle) {
      this.title = title;
      this.subtitle = subtitle;
    }

    public String title() {
      return title;
    }

    public String subtitle() {
      return subtitle;
    }
  }
}
