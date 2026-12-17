package io.github.liquibaseui.app.presentation;

/** Summary card for one environment above the overview matrix. Labels are localized by the view. */
public record EnvironmentCardView(String environmentName, int rank, long deployedCount, long knownCount) {

  public EnvironmentCardView {
    environmentName = Texts.required(environmentName, "environmentName");
    if (rank < 1) {
      throw new IllegalArgumentException("rank must be >= 1");
    }
    if (deployedCount < 0 || knownCount < 0 || deployedCount > knownCount) {
      throw new IllegalArgumentException("counts must satisfy 0 <= deployedCount <= knownCount");
    }
  }
}
