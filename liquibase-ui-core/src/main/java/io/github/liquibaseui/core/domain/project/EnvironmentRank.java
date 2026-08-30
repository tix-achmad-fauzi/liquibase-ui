package io.github.liquibaseui.core.domain.project;

public record EnvironmentRank(int value) {

  public EnvironmentRank {
    if (value < 1) {
      throw new IllegalArgumentException("environment rank must be >= 1");
    }
  }
}
