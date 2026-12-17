package io.github.liquibaseui.app.navigation;

/** Sidebar groups, in display order (docs/v7/TECH.md §7.2). */
public enum NavGroup {
  WORKSPACE("nav.workspace"),
  OPERATIONS("nav.operations"),
  ENVIRONMENT("nav.environment"),
  SETUP("nav.setup");

  private final String labelKey;

  NavGroup(String labelKey) {
    this.labelKey = labelKey;
  }

  public String labelKey() {
    return labelKey;
  }
}
