package io.github.liquibaseui.app.presentation;

/** One changeset in a rollback scope and whether it can be rolled back. */
public record RollbackRowView(
    int order,
    String changeset,
    String rollbackSnippet,
    boolean rollbackDefined,
    boolean rollbackSupported,
    String warning
) {

  public RollbackRowView {
    if (order < 1) {
      throw new IllegalArgumentException("order must be >= 1");
    }
    changeset = Texts.present(changeset, "changeset");
    rollbackSnippet = Texts.present(rollbackSnippet, "rollbackSnippet");
    warning = Texts.present(warning, "warning");
  }

  public boolean executable() {
    return rollbackDefined && rollbackSupported;
  }
}
