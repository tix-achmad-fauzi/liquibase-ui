package io.github.liquibaseui.app.presentation;

/** One promotion-gate row ({@code status} is e.g. PASS or BLOCKED) with its evidence. */
public record GateRowView(int order, String gateName, String status, String evidence) {

  public GateRowView {
    if (order < 1) {
      throw new IllegalArgumentException("order must be >= 1");
    }
    gateName = Texts.present(gateName, "gateName");
    status = Texts.present(status, "status");
    evidence = Texts.present(evidence, "evidence");
  }

  boolean passed() {
    return "PASS".equals(status);
  }

  boolean blocked() {
    return "BLOCKED".equals(status);
  }
}
