package io.github.liquibaseui.app.presentation;

/** One environment cell of the overview matrix, ready for display. */
public record MatrixCellView(String state, String description, String historyRow) {

  public MatrixCellView {
    state = Texts.required(state, "state");
    description = Texts.required(description, "description");
    historyRow = Texts.required(historyRow, "historyRow");
  }

  public boolean deployed() {
    return "DEPLOYED".equals(state);
  }
}
