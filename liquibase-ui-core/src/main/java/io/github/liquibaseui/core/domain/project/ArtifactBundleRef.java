package io.github.liquibaseui.core.domain.project;

import java.util.List;
import java.util.Objects;

public record ArtifactBundleRef(String extensionSha256, List<String> dependencySha256) {

  public ArtifactBundleRef {
    extensionSha256 = normalized(extensionSha256, "extensionSha256");
    dependencySha256 = List.copyOf(Objects.requireNonNull(dependencySha256, "dependencySha256 is required"));
    dependencySha256 = dependencySha256.stream()
        .map(value -> normalized(value, "dependencySha256 item"))
        .toList();
  }

  private static String normalized(String value, String fieldName) {
    Objects.requireNonNull(value, fieldName + " is required");
    String normalized = value.trim();
    if (normalized.isEmpty()) {
      throw new IllegalArgumentException(fieldName + " must not be empty");
    }
    return normalized;
  }
}
