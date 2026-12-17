package io.github.liquibaseui.app.presentation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.liquibaseui.core.domain.changelog.ChangesetKey;
import io.github.liquibaseui.core.domain.overview.MatrixCell;
import io.github.liquibaseui.core.domain.overview.MatrixRow;
import io.github.liquibaseui.core.domain.overview.MatrixSnapshot;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class MatrixRowMapperTest {

  private static final List<String> ENVIRONMENTS = List.of("dev", "stage", "prod");

  @Test
  void toRows_whenCellsPresent_keepsGivenEnvironmentOrderAndFillsMissingAsNotDeployed() {
    MatrixSnapshot snapshot = snapshot(List.of(row(1, Map.of(
        "prod", new MatrixCell("PENDING", "State: PENDING"),
        "dev", new MatrixCell("DEPLOYED", "State: DEPLOYED")
    ))));

    List<MatrixRowView> rows = MatrixRowMapper.toRows(snapshot, ENVIRONMENTS);

    MatrixRowView row = rows.getFirst();
    assertEquals("db/changelog.yaml::demo::1", row.changesetKeyDisplay());
    assertEquals(ENVIRONMENTS, List.copyOf(row.cellsByEnvironment().keySet()));
    assertEquals("DEPLOYED", row.cellsByEnvironment().get("dev").state());
    assertEquals("NOT_DEPLOYED", row.cellsByEnvironment().get("stage").state());
    assertTrue(row.cellsByEnvironment().get("stage").historyRow().contains("DATABASECHANGELOG"));
    assertEquals("PENDING", row.cellsByEnvironment().get("prod").state());
  }

  @Test
  void cellDetail_whenCellSelected_showsLiquibaseHistoryDetails() {
    MatrixRowView row = MatrixRowMapper.toRows(
        snapshot(List.of(row(1, Map.of("dev", new MatrixCell("DEPLOYED", "State: DEPLOYED"))))),
        List.of("dev")
    ).getFirst();

    String detail = MatrixRowMapper.cellDetail(row, "dev").orElseThrow();

    assertTrue(detail.contains("DATABASECHANGELOG"));
    assertTrue(detail.contains("DEPLOYED"));
    assertTrue(detail.startsWith("dev | "));
  }

  @Test
  void cellDetail_whenEnvironmentNotInRow_isEmpty() {
    MatrixRowView row = MatrixRowMapper.toRows(
        snapshot(List.of(row(1, Map.of("dev", new MatrixCell("DEPLOYED", "State: DEPLOYED"))))),
        List.of("dev")
    ).getFirst();

    assertTrue(MatrixRowMapper.cellDetail(row, "prod").isEmpty());
  }

  @Test
  void toRows_whenLargeDatasetLoaded_retainsRowCount() {
    List<MatrixRow> matrixRows = IntStream.range(0, 600)
        .mapToObj(index -> row(index, Map.of("dev", new MatrixCell("PENDING", "State: PENDING"))))
        .toList();

    assertEquals(600, MatrixRowMapper.toRows(snapshot(matrixRows), List.of("dev", "stage")).size());
  }

  @Test
  void environmentCards_whenRowsMapped_countDeployedPerEnvironmentInRankOrder() {
    List<MatrixRowView> rows = MatrixRowMapper.toRows(snapshot(List.of(
        row(1, Map.of("dev", new MatrixCell("DEPLOYED", "State: DEPLOYED"), "stage", new MatrixCell("PENDING", "State: PENDING"))),
        row(2, Map.of("dev", new MatrixCell("DEPLOYED", "State: DEPLOYED")))
    )), List.of("dev", "stage"));

    List<EnvironmentCardView> cards = MatrixRowMapper.environmentCards(rows, List.of("dev", "stage"));

    assertEquals(List.of(
        new EnvironmentCardView("dev", 1, 2, 2),
        new EnvironmentCardView("stage", 2, 0, 2)
    ), cards);
  }

  private static MatrixSnapshot snapshot(List<MatrixRow> rows) {
    return new MatrixSnapshot("orders", Instant.parse("2026-12-09T00:00:00Z"), rows);
  }

  private static MatrixRow row(int index, Map<String, MatrixCell> cells) {
    return new MatrixRow(index, new ChangesetKey(Path.of("db/changelog.yaml"), "demo", String.valueOf(index)), cells);
  }

  @Test
  void environmentCards_countChecksumDriftAsDeployed() {
    List<MatrixRowView> rows = MatrixRowMapper.toRows(snapshot(List.of(
        row(1, Map.of("prod", new MatrixCell("CHECKSUM_DRIFT", "State: CHECKSUM_DRIFT"))),
        row(2, Map.of("prod", new MatrixCell("UNAVAILABLE", "Connection unavailable")))
    )), List.of("prod"));

    EnvironmentCardView card = MatrixRowMapper.environmentCards(rows, List.of("prod")).getFirst();

    assertEquals(1, card.deployedCount());
    assertEquals(2, card.knownCount());
  }
}
