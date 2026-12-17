package io.github.liquibaseui.core.domain.project;

/**
 * Format of the changelog files scaffolded for a new project (docs/v10/PLAN.md, Assumption 4).
 *
 * <p>The SQL format keeps its masters in YAML: a formatted SQL file cannot act as an include master,
 * because Liquibase ignores include lines inside it without an error (v10 Task 1 spike).
 */
public enum ChangelogFormat {
  YAML("yaml", "yaml"),
  XML("xml", "xml"),
  SQL("yaml", "sql");

  private final String masterExtension;
  private final String exampleExtension;

  ChangelogFormat(String masterExtension, String exampleExtension) {
    this.masterExtension = masterExtension;
    this.exampleExtension = exampleExtension;
  }

  /** File extension of the master changelogs, without the dot. */
  public String masterExtension() {
    return masterExtension;
  }

  /** File extension of the example changeset files, without the dot. */
  public String exampleExtension() {
    return exampleExtension;
  }
}
