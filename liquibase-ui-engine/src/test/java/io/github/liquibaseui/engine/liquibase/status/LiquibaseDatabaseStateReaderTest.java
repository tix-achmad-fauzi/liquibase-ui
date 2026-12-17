package io.github.liquibaseui.engine.liquibase.status;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.liquibaseui.core.domain.changelog.Checksum;
import io.github.liquibaseui.core.domain.changelog.ChangesetKey;
import io.github.liquibaseui.core.domain.changelog.ChangesetState;
import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.core.port.DatabaseStateReader;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class LiquibaseDatabaseStateReaderTest {

  @Test
  void status_whenRequested_returnsPendingAndAppliedStates() {
    ConnectionId connectionId = ConnectionId.random();
    LiquibaseDatabaseStateReader reader = new LiquibaseDatabaseStateReader(
        id -> List.of(
            new DatabaseStateReader.ChangesetStatus(
                new ChangesetKey(Path.of("a.yaml"), "demo", "1"),
                new Checksum("LIQUIBASE", "8:aaa"),
                ChangesetState.PENDING
            ),
            new DatabaseStateReader.ChangesetStatus(
                new ChangesetKey(Path.of("b.yaml"), "demo", "2"),
                new Checksum("LIQUIBASE", "8:bbb"),
                ChangesetState.DEPLOYED
            )
        ),
        id -> List.of()
    );

    List<DatabaseStateReader.ChangesetStatus> statuses = reader.status(connectionId);

    assertThat(statuses).hasSize(2);
    assertThat(statuses).anyMatch(item -> item.state() == ChangesetState.PENDING);
    assertThat(statuses).anyMatch(item -> item.state() == ChangesetState.DEPLOYED);
  }

  @Test
  void history_whenRequested_mapsExpectedFields() {
    Instant now = Instant.parse("2026-08-30T00:00:00Z");
    LiquibaseDatabaseStateReader reader = new LiquibaseDatabaseStateReader(
        id -> List.of(),
        id -> List.of(
            new DatabaseStateReader.HistoryEntry(
                "deploy-1",
                now,
                1250L,
                new ChangesetKey(Path.of("a.yaml"), "demo", "1"),
                new Checksum("LIQUIBASE", "8:aaa"),
                "release-1"
            )
        )
    );

    DatabaseStateReader.HistoryEntry entry = reader.history(ConnectionId.random(), 10).getFirst();
    assertThat(entry.deploymentId()).isEqualTo("deploy-1");
    assertThat(entry.executedAt()).isEqualTo(now);
    assertThat(entry.executionMillis()).isEqualTo(1250L);
    assertThat(entry.tag()).isEqualTo("release-1");
  }

  @Test
  void statusAndHistory_whenScopedTrackingTableUsed_callsScopedSuppliers() {
    ConnectionId connectionId = ConnectionId.random();
    LiquibaseDatabaseStateReader reader = new LiquibaseDatabaseStateReader(
        id -> List.of(),
        id -> List.of(),
        (id, table) -> List.of(new DatabaseStateReader.ChangesetStatus(
            new ChangesetKey(Path.of(table + ".yaml"), "demo", "1"),
            new Checksum("LIQUIBASE", "8:abc"),
            ChangesetState.DEPLOYED
        )),
        (id, table) -> List.of(new DatabaseStateReader.HistoryEntry(
            "deploy-" + table,
            Instant.parse("2026-08-30T00:00:00Z"),
            1L,
            new ChangesetKey(Path.of(table + ".yaml"), "demo", "1"),
            new Checksum("LIQUIBASE", "8:abc")
        ))
    );

    var scopedStatus = reader.status(connectionId, "DATABASECHANGELOG_DML");
    var scopedHistory = reader.history(connectionId, 5, "DATABASECHANGELOG_DML");

    assertThat(scopedStatus.getFirst().key().path().toString()).contains("DATABASECHANGELOG_DML");
    assertThat(scopedHistory.getFirst().deploymentId()).isEqualTo("deploy-DATABASECHANGELOG_DML");
  }
}
