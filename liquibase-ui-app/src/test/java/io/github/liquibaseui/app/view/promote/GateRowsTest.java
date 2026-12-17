package io.github.liquibaseui.app.view.promote;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.liquibaseui.app.view.promote.GateRows.GateRow;
import io.github.liquibaseui.app.view.promote.GateRows.Kind;
import io.github.liquibaseui.core.domain.changelog.ChangesetKey;
import io.github.liquibaseui.core.domain.changelog.ChangesetState;
import io.github.liquibaseui.core.domain.changelog.Checksum;
import io.github.liquibaseui.core.domain.changelog.NormalizedChangeset;
import io.github.liquibaseui.core.domain.operation.GateBlockCode;
import io.github.liquibaseui.core.domain.operation.PromotionGateResult;
import io.github.liquibaseui.core.port.DatabaseStateReader.ChangesetStatus;
import io.github.liquibaseui.core.service.PromotionGateService;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/** Row badges and evidence for each gate outcome, from the real {@link PromotionGateService}. */
class GateRowsTest {

  private static final Path CHANGELOG = Path.of("ddl/changelog.yaml");
  private final PromotionGateService gateService = new PromotionGateService();
  private final List<NormalizedChangeset> changesets = IntStream.range(0, 4).mapToObj(GateRowsTest::changeset).toList();

  @Test
  void lowestRank_everyPendingChangesetIsPromotable() {
    List<ChangesetStatus> target = List.of(deployed(0));
    PromotionGateResult gate = gateService.evaluate(changesets, List.of(), target, true, false, null);

    List<GateRow> rows = GateRows.rows(input(target, List.of(), gate, Optional.empty()));

    assertThat(rows).extracting(GateRow::kind)
        .containsExactly(Kind.ALREADY_THERE, Kind.PROMOTABLE, Kind.PROMOTABLE, Kind.PROMOTABLE);
    assertThat(rows.get(1).evidenceKey()).isEqualTo("promote.row.lowestRank");
    assertThat(rows.get(0).evidenceArgs()).containsExactly("orders@prod");
    assertThat(rows).extracting(GateRow::order).containsExactly(1, 2, 3, 4);
  }

  @Test
  void gap_marksTheBoundaryAndBlocksWhatFollows_butKeepsThePrefixPromotable() {
    List<ChangesetStatus> predecessor = List.of(deployed(0), deployed(1));
    List<ChangesetStatus> target = List.of(deployed(0));
    PromotionGateResult gate = gateService.evaluate(changesets, predecessor, target, false, false, null);

    List<GateRow> rows = GateRows.rows(input(target, predecessor, gate, Optional.of("orders@staging")));

    assertThat(rows).extracting(GateRow::kind)
        .containsExactly(Kind.ALREADY_THERE, Kind.PROMOTABLE, Kind.NOT_IN_PREDECESSOR, Kind.BLOCKED);
    assertThat(rows.get(1).evidenceArgs()).containsExactly("orders@staging");
    assertThat(rows.get(3).evidenceKey()).isEqualTo("promote.row.blockedByGap");
    assertThat(rows.get(3).evidenceArgs()).containsExactly("c-2");
    assertThat(GateRows.blockCode(gate)).contains(GateBlockCode.GAP);
    assertThat(GateRows.overridable(gate)).isTrue();
  }

  @Test
  void checksumDriftAgainstPredecessor_showsBothChecksums() {
    List<ChangesetStatus> predecessor = List.of(deployed(0), status(1, "9:edited"));
    PromotionGateResult gate = gateService.evaluate(changesets, predecessor, List.of(), false, false, null);

    List<GateRow> rows = GateRows.rows(input(List.of(), predecessor, gate, Optional.of("orders@staging")));

    assertThat(rows).extracting(GateRow::kind)
        .containsExactly(Kind.PROMOTABLE, Kind.CHECKSUM_DRIFT, Kind.BLOCKED, Kind.BLOCKED);
    assertThat(rows.get(1).evidenceArgs()).containsExactly("9:sum-1", "9:edited", "orders@staging");
    assertThat(GateRows.overridable(gate)).isTrue();
  }

  @Test
  void driftOnTarget_blocksEverything_andCannotBeOverridden() {
    List<ChangesetStatus> predecessor = changesets.stream().map(value -> deployed(value.executionIndex())).toList();
    List<ChangesetStatus> target = List.of(deployed(0), status(1, "9:hotfix"));
    PromotionGateResult gate = gateService.evaluate(changesets, predecessor, target, false, false, null);

    List<GateRow> rows = GateRows.rows(input(target, predecessor, gate, Optional.of("orders@staging")));

    assertThat(rows).extracting(GateRow::kind)
        .containsExactly(Kind.ALREADY_THERE, Kind.TARGET_DRIFT, Kind.BLOCKED, Kind.BLOCKED);
    assertThat(rows.get(2).evidenceKey()).isEqualTo("promote.row.blockedByTargetDrift");
    assertThat(GateRows.overridable(gate)).isFalse();
  }

  @Test
  void unreadablePredecessor_blocksEveryPendingRow() {
    List<ChangesetStatus> target = List.of(deployed(0));

    List<GateRow> rows = GateRows.rows(input(target, List.of(), null, Optional.of("orders@staging")));

    assertThat(rows).extracting(GateRow::kind)
        .containsExactly(Kind.ALREADY_THERE, Kind.BLOCKED, Kind.BLOCKED, Kind.BLOCKED);
    assertThat(rows.get(1).evidenceKey()).isEqualTo("promote.row.predecessorUnreadable");
  }

  @Test
  void override_makesEveryPendingRowPromotable() {
    List<ChangesetStatus> predecessor = List.of(deployed(0));
    PromotionGateResult gate = gateService.evaluate(changesets, predecessor, List.of(), false, true,
        "Hotfix approved in CAB-1234");

    List<GateRow> rows = GateRows.rows(input(List.of(), predecessor, gate, Optional.of("orders@staging")));

    assertThat(rows).extracting(GateRow::kind).containsOnly(Kind.PROMOTABLE);
    assertThat(rows.get(3).evidenceKey()).isEqualTo("promote.row.override");
    assertThat(GateRows.blockCode(gate)).isEmpty();
  }

  @Test
  void pendingStatus_isNeverEvidenceOfDeployment() {
    List<ChangesetStatus> target = List.of(new ChangesetStatus(changesets.get(0).key(), changesets.get(0).checksum(),
        ChangesetState.PENDING));
    PromotionGateResult gate = gateService.evaluate(changesets, List.of(), target, true, false, null);

    List<GateRow> rows = GateRows.rows(input(target, List.of(), gate, Optional.empty()));

    assertThat(rows.get(0).kind()).isEqualTo(Kind.PROMOTABLE);
  }

  private GateRows.Input input(List<ChangesetStatus> target, List<ChangesetStatus> predecessor,
      PromotionGateResult gate, Optional<String> predecessorName) {
    return new GateRows.Input(changesets, target, predecessor, Optional.ofNullable(gate), "orders@prod", predecessorName);
  }

  private ChangesetStatus deployed(int index) {
    return new ChangesetStatus(changesets.get(index).key(), changesets.get(index).checksum(), ChangesetState.DEPLOYED);
  }

  private ChangesetStatus status(int index, String checksum) {
    return new ChangesetStatus(changesets.get(index).key(), new Checksum("LIQUIBASE", checksum), ChangesetState.DEPLOYED);
  }

  private static NormalizedChangeset changeset(int index) {
    return new NormalizedChangeset(index, new ChangesetKey(CHANGELOG, "a.novak", "c-" + index),
        new Checksum("LIQUIBASE", "9:sum-" + index), Set.of(), Set.of(), true, "createTable", false);
  }
}
