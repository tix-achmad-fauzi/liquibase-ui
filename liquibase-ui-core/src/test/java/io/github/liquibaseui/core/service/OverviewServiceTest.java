package io.github.liquibaseui.core.service;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.liquibaseui.core.domain.changelog.Checksum;
import io.github.liquibaseui.core.domain.changelog.ChangesetKey;
import io.github.liquibaseui.core.domain.changelog.NormalizedChangeset;
import io.github.liquibaseui.core.domain.overview.MatrixSnapshot;
import io.github.liquibaseui.core.domain.project.Environment;
import io.github.liquibaseui.core.domain.project.EnvironmentId;
import io.github.liquibaseui.core.domain.project.EnvironmentRank;
import io.github.liquibaseui.core.port.DatabaseStateReader;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class OverviewServiceTest {

  @Test
  void snapshot_whenEnvironmentUnavailable_marksColumnUnavailable() {
    OverviewService service = new OverviewService(() -> Instant.parse("2026-08-30T12:00:00Z"));
    Environment dev = new Environment(EnvironmentId.random(), "dev", new EnvironmentRank(1), false);
    Environment stage = new Environment(EnvironmentId.random(), "stage", new EnvironmentRank(2), false);
    NormalizedChangeset changeset = changeset("1", "8:abc");

    MatrixSnapshot snapshot = service.snapshot(
        "orders",
        List.of(changeset),
        List.of(dev, stage),
        Map.of(dev.id(), List.of(status("1", "8:abc"))),
        Map.of(),
        Map.of()
    );

    assertThat(snapshot.rows()).hasSize(1);
    assertThat(snapshot.rows().getFirst().cellsByEnvironment().get("stage").state()).isEqualTo("UNAVAILABLE");
  }

  @Test
  void snapshot_whenDriftAndBlockedExist_prefersChecksumDriftState() {
    OverviewService service = new OverviewService(() -> Instant.parse("2026-08-30T12:00:00Z"));
    Environment prod = new Environment(EnvironmentId.random(), "prod", new EnvironmentRank(3), true);
    NormalizedChangeset changeset = changeset("2", "8:new");

    MatrixSnapshot snapshot = service.snapshot(
        "orders",
        List.of(changeset),
        List.of(prod),
        Map.of(prod.id(), List.of(status("2", "8:old"))),
        Map.of(prod.id(), Set.of(changeset.key())),
        Map.of(prod.id(), Set.of(changeset.key()))
    );

    assertThat(snapshot.rows().getFirst().cellsByEnvironment().get("prod").state()).isEqualTo("CHECKSUM_DRIFT");
  }

  @Test
  void snapshot_whenPendingBlockedAndFailedExist_rendersExpectedCellStates() {
    OverviewService service = new OverviewService(() -> Instant.parse("2026-08-30T12:00:00Z"));
    Environment stage = new Environment(EnvironmentId.random(), "stage", new EnvironmentRank(2), false);
    NormalizedChangeset deployed = changeset("10", "8:a");
    NormalizedChangeset pending = changeset("11", "8:b");
    NormalizedChangeset blocked = changeset("12", "8:c");
    NormalizedChangeset failed = changeset("13", "8:d");

    MatrixSnapshot snapshot = service.snapshot(
        "orders",
        List.of(deployed, pending, blocked, failed),
        List.of(stage),
        Map.of(stage.id(), List.of(status("10", "8:a"))),
        Map.of(stage.id(), Set.of(blocked.key())),
        Map.of(stage.id(), Set.of(failed.key()))
    );

    assertThat(snapshot.rows()).hasSize(4);
    assertThat(snapshot.rows().get(0).cellsByEnvironment().get("stage").state()).isEqualTo("DEPLOYED");
    assertThat(snapshot.rows().get(1).cellsByEnvironment().get("stage").state()).isEqualTo("PENDING");
    assertThat(snapshot.rows().get(2).cellsByEnvironment().get("stage").state()).isEqualTo("BLOCKED_BY_GATE");
    assertThat(snapshot.rows().get(3).cellsByEnvironment().get("stage").state()).isEqualTo("FAILED");
  }

  @Test
  void snapshot_whenLiveStatusesChange_recomputesStateWithoutLocalCache() {
    OverviewService service = new OverviewService(() -> Instant.parse("2026-08-30T12:00:00Z"));
    Environment dev = new Environment(EnvironmentId.random(), "dev", new EnvironmentRank(1), false);
    NormalizedChangeset changeset = changeset("20", "8:same");

    MatrixSnapshot first = service.snapshot(
        "orders",
        List.of(changeset),
        List.of(dev),
        Map.of(dev.id(), List.of()),
        Map.of(),
        Map.of()
    );
    MatrixSnapshot second = service.snapshot(
        "orders",
        List.of(changeset),
        List.of(dev),
        Map.of(dev.id(), List.of(status("20", "8:same"))),
        Map.of(),
        Map.of()
    );

    assertThat(first.rows().getFirst().cellsByEnvironment().get("dev").state()).isEqualTo("PENDING");
    assertThat(second.rows().getFirst().cellsByEnvironment().get("dev").state()).isEqualTo("DEPLOYED");
  }

  @Test
  void snapshot_whenLiveStatusIsPending_showsPendingNotDeployed() {
    OverviewService service = new OverviewService(() -> Instant.parse("2026-08-30T12:00:00Z"));
    Environment dev = new Environment(EnvironmentId.random(), "dev", new EnvironmentRank(1), false);
    NormalizedChangeset changeset = changeset("30", "8:x");
    DatabaseStateReader.ChangesetStatus pending = new DatabaseStateReader.ChangesetStatus(
        changeset.key(), changeset.checksum(), io.github.liquibaseui.core.domain.changelog.ChangesetState.PENDING);

    MatrixSnapshot snapshot = service.snapshot(
        "orders", List.of(changeset), List.of(dev), Map.of(dev.id(), List.of(pending)), Map.of(), Map.of());

    assertThat(snapshot.rows().getFirst().cellsByEnvironment().get("dev").state()).isEqualTo("PENDING");
  }

  private static NormalizedChangeset changeset(String id, String checksum) {
    return new NormalizedChangeset(
        Integer.parseInt(id),
        new ChangesetKey(Path.of("master.yaml"), "demo", id),
        new Checksum("LIQUIBASE", checksum),
        Set.of(),
        Set.of(),
        true
    );
  }

  private static DatabaseStateReader.ChangesetStatus status(String id, String checksum) {
    return new DatabaseStateReader.ChangesetStatus(
        new ChangesetKey(Path.of("master.yaml"), "demo", id),
        new Checksum("LIQUIBASE", checksum),
        io.github.liquibaseui.core.domain.changelog.ChangesetState.DEPLOYED
    );
  }
}
