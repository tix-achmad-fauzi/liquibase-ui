package io.github.liquibaseui.app.presentation;

import io.github.liquibaseui.core.domain.overview.MatrixCell;
import io.github.liquibaseui.core.domain.overview.MatrixRow;
import io.github.liquibaseui.core.domain.overview.MatrixSnapshot;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Maps an {@link MatrixSnapshot} to matrix rows, environment cards and cell details.
 *
 * <p>Environment order is passed in explicitly (rank order): core {@code MatrixRow} stores cells in
 * an unordered map, so it cannot provide column order.
 */
public final class MatrixRowMapper {

  static final String NOT_DEPLOYED = "NOT_DEPLOYED";
  /** States where the database has the changeset applied (drift: applied, but changed since). */
  static final Set<String> APPLIED_STATES = Set.of("DEPLOYED", "CHECKSUM_DRIFT");

  private MatrixRowMapper() {
  }

  public static List<MatrixRowView> toRows(MatrixSnapshot snapshot, List<String> environmentNames) {
    Objects.requireNonNull(snapshot, "snapshot is required");
    List<String> environments = List.copyOf(Objects.requireNonNull(environmentNames, "environmentNames are required"));
    return snapshot.rows().stream().map(row -> toRow(row, environments)).toList();
  }

  /**
   * Cards in the given environment order; rank is the 1-based position. A changeset counts as
   * deployed when the database has it applied, including a checksum drift.
   */
  public static List<EnvironmentCardView> environmentCards(List<MatrixRowView> rows, List<String> environmentNames) {
    Objects.requireNonNull(rows, "rows are required");
    Objects.requireNonNull(environmentNames, "environmentNames are required");
    List<EnvironmentCardView> cards = new ArrayList<>();
    for (int index = 0; index < environmentNames.size(); index++) {
      String environment = environmentNames.get(index);
      List<MatrixCellView> cells = rows.stream()
          .map(row -> row.cell(environment))
          .flatMap(Optional::stream)
          .toList();
      long deployed = cells.stream().filter(cell -> APPLIED_STATES.contains(cell.state())).count();
      cards.add(new EnvironmentCardView(environment, index + 1, deployed, cells.size()));
    }
    return List.copyOf(cards);
  }

  /**
   * Detail line for a selected cell ("environment | changeset | state | history"), or empty when the
   * environment has no cell for that row (the view shows a localized "no history row" message).
   */
  public static Optional<String> cellDetail(MatrixRowView row, String environmentName) {
    Objects.requireNonNull(row, "row is required");
    Objects.requireNonNull(environmentName, "environmentName is required");
    return row.cell(environmentName).map(cell -> String.join(
        " | ", environmentName, row.changesetKeyDisplay(), cell.state(), cell.historyRow()
    ));
  }

  private static MatrixRowView toRow(MatrixRow row, List<String> environments) {
    String changesetKey = row.changesetKey().path() + "::" + row.changesetKey().author() + "::" + row.changesetKey().id();
    Map<String, MatrixCellView> cells = new LinkedHashMap<>();
    for (String environment : environments) {
      MatrixCell cell = row.cellsByEnvironment().get(environment);
      cells.put(environment, cell == null
          ? new MatrixCellView(
              NOT_DEPLOYED,
              "State: " + NOT_DEPLOYED,
              "DATABASECHANGELOG row unavailable for " + changesetKey)
          : new MatrixCellView(
              cell.state(),
              cell.description(),
              "DATABASECHANGELOG key=" + changesetKey + ", detail=" + cell.description()));
    }
    return new MatrixRowView(row.executionIndex(), changesetKey, cells);
  }
}
