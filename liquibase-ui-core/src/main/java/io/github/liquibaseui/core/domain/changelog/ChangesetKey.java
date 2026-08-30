package io.github.liquibaseui.core.domain.changelog;

import java.nio.file.Path;
import java.util.Objects;

public record ChangesetKey(Path path, String author, String id) {

  public ChangesetKey {
    Objects.requireNonNull(path, "path is required");
    author = normalized(author, "author");
    id = normalized(id, "id");
  }

  private static String normalized(String input, String field) {
    Objects.requireNonNull(input, field + " is required");
    String normalized = input.trim();
    if (normalized.isEmpty()) {
      throw new IllegalArgumentException(field + " must not be empty");
    }
    return normalized;
  }
}
