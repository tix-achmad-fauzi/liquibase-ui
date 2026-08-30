package io.github.liquibaseui.core.domain.project;

import java.util.Objects;

public record ArtifactId(String sha256, String mavenCoordinates) {

  public ArtifactId {
    sha256 = normalized(sha256, "artifact sha256");
    mavenCoordinates = normalized(mavenCoordinates, "artifact maven coordinates");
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
