package io.github.liquibaseui.app.presentation;

import java.util.List;
import java.util.Objects;

/** Counts of promotion-gate rows by outcome; the view formats the label. */
public record GateSummary(int total, long passed, long blocked) {

  public static GateSummary of(List<GateRowView> rows) {
    Objects.requireNonNull(rows, "rows are required");
    return new GateSummary(
        rows.size(),
        rows.stream().filter(GateRowView::passed).count(),
        rows.stream().filter(GateRowView::blocked).count()
    );
  }
}
