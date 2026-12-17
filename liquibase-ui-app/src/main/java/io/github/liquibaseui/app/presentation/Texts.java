package io.github.liquibaseui.app.presentation;

import java.util.Objects;

/** Null/blank normalization shared by the presentation records. */
final class Texts {

  private Texts() {
  }

  /** Non-null, trimmed; may be empty. */
  static String present(String value, String fieldName) {
    return Objects.requireNonNull(value, fieldName + " is required").trim();
  }

  /** Non-null, trimmed, non-empty. */
  static String required(String value, String fieldName) {
    String trimmed = present(value, fieldName);
    if (trimmed.isEmpty()) {
      throw new IllegalArgumentException(fieldName + " must not be blank");
    }
    return trimmed;
  }

  static String nullToEmpty(String value) {
    return value == null ? "" : value;
  }
}
