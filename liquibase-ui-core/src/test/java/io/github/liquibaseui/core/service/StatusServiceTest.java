package io.github.liquibaseui.core.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.liquibaseui.core.domain.changelog.ChangesetKey;
import io.github.liquibaseui.core.domain.changelog.ChangesetState;
import io.github.liquibaseui.core.domain.changelog.Checksum;
import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.core.port.DatabaseStateReader;
import io.github.liquibaseui.core.port.DatabaseStateReader.ChangesetStatus;
import io.github.liquibaseui.core.port.DatabaseStateReader.HistoryEntry;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

class StatusServiceTest {

  private static final ChangesetStatus DDL = status("ddl-1", ChangesetState.DEPLOYED);
  private static final ChangesetStatus DML = status("dml-1", ChangesetState.PENDING);

  private final StatusService service = new StatusService(new TwoTableReader());

  @Test
  void status_withTrackingTable_readsThatTable() {
    ConnectionId id = ConnectionId.random();

    assertThat(service.status(id, "DATABASECHANGELOG_DML")).containsExactly(DML);
    assertThat(service.status(id)).containsExactly(DDL);
  }

  @Test
  void status_withoutTrackingTable_isRejected() {
    assertThatThrownBy(() -> service.status(ConnectionId.random(), null)).isInstanceOf(NullPointerException.class);
  }

  @Test
  void pendingAndApplied_filterTheDefaultTable() {
    ConnectionId id = ConnectionId.random();

    assertThat(service.applied(id)).containsExactly(DDL);
    assertThat(service.pending(id)).isEmpty();
  }

  private static ChangesetStatus status(String id, ChangesetState state) {
    return new ChangesetStatus(new ChangesetKey(Path.of("db/changelog.yaml"), "lbui", id),
        new Checksum("LIQUIBASE", "9:" + id), state);
  }

  /** DDL statuses by default; DML statuses for the DML tracking table. */
  private static final class TwoTableReader implements DatabaseStateReader {

    @Override
    public List<ChangesetStatus> status(ConnectionId connectionId) {
      return List.of(DDL);
    }

    @Override
    public List<ChangesetStatus> status(ConnectionId connectionId, String trackingTableName) {
      return "DATABASECHANGELOG_DML".equals(trackingTableName) ? List.of(DML) : List.of(DDL);
    }

    @Override
    public List<HistoryEntry> history(ConnectionId connectionId, int limit) {
      return List.of();
    }
  }
}
