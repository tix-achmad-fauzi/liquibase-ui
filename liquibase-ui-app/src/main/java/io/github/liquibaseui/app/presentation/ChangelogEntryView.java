package io.github.liquibaseui.app.presentation;

/** One changeset in the read-only Changelogs lists. {@code rollback} is "defined" or "none defined". */
public record ChangelogEntryView(
    int order,
    String sourcePath,
    String author,
    String changesetId,
    String contexts,
    String labels,
    String rollback,
    String changeType,
    boolean extensionChangeType
) {

  public ChangelogEntryView {
    if (order < 1) {
      throw new IllegalArgumentException("order must be >= 1");
    }
    sourcePath = Texts.present(sourcePath, "sourcePath");
    author = Texts.present(author, "author");
    changesetId = Texts.present(changesetId, "changesetId");
    contexts = Texts.present(contexts, "contexts");
    labels = Texts.present(labels, "labels");
    rollback = Texts.present(rollback, "rollback");
    changeType = Texts.present(changeType, "changeType");
  }
}
