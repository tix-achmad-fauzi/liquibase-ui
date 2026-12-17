package io.github.liquibaseui.app.view.rollback;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import io.github.liquibaseui.app.view.rollback.RollbackScopeLoader.Row;
import io.github.liquibaseui.core.domain.changelog.ChangesetKey;
import io.github.liquibaseui.core.domain.changelog.ChangesetState;
import io.github.liquibaseui.core.domain.changelog.Checksum;
import io.github.liquibaseui.core.domain.operation.RollbackTarget;
import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.core.port.DatabaseStateReader;
import io.github.liquibaseui.core.port.DatabaseStateReader.ChangesetStatus;
import io.github.liquibaseui.core.service.OperationPlanner;
import io.github.liquibaseui.core.service.RollbackService;
import io.github.liquibaseui.core.service.RollbackService.RollbackCandidate;
import io.github.liquibaseui.core.service.StatusService;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class RollbackScopeLoaderTest {

  private static final Path DDL = Path.of("ddl/changelog.yaml");
  private static final ConnectionId CONNECTION = ConnectionId.random();

  private final DatabaseStateReader stateReader = mock(DatabaseStateReader.class);
  private final List<RollbackCandidate> candidates = new ArrayList<>();
  private final List<RollbackTarget> scoped = new ArrayList<>();
  private final RollbackScopeLoader loader = new RollbackScopeLoader(new StatusService(stateReader),
      new RollbackService(mock(OperationPlanner.class), (connectionId, target) -> {
        scoped.add(target);
        return candidates;
      }, (connectionId, target) -> "unused"));

  @Test
  void withoutTarget_listsAppliedAndFailedNewestFirst_noneInScope_andReadsNoScope() {
    when(stateReader.status(CONNECTION)).thenReturn(List.of(
        status("001", ChangesetState.DEPLOYED), status("002", ChangesetState.FAILED),
        status("003", ChangesetState.CHECKSUM_DRIFT), status("004", ChangesetState.PENDING)));

    List<Row> rows = loader.load(CONNECTION, Optional.empty());

    assertThat(rows).extracting(row -> row.key().id()).containsExactly("003", "002", "001");
    assertThat(rows).noneMatch(Row::inScope);
    assertThat(scoped).isEmpty();
  }

  @Test
  void scopedRowsComeFirst_matchedDespitePathSpelling_andUnmatchedCandidatesStayVisible() {
    when(stateReader.status(CONNECTION)).thenReturn(List.of(
        status("001", ChangesetState.DEPLOYED), status("002", ChangesetState.DEPLOYED)));
    candidates.add(new RollbackCandidate("classpath:/ddl\\changelog.yaml::002::a.lee", true, true));
    candidates.add(new RollbackCandidate("ddl/other.yaml::x-1::b.kim", false, false));

    List<Row> rows = loader.load(CONNECTION, Optional.of(RollbackTarget.byDate(Instant.parse("2026-12-01T00:00:00Z"))));

    assertThat(rows).extracting(row -> row.key().id()).containsExactly("002", "x-1", "001");
    assertThat(rows).extracting(Row::inScope).containsExactly(true, true, false);
    assertThat(rows.get(0).key()).isEqualTo(new ChangesetKey(DDL, "a.lee", "002"));
    assertThat(rows.get(1).key()).isEqualTo(new ChangesetKey(Path.of("ddl/other.yaml"), "b.kim", "x-1"));
    assertThat(scoped).containsExactly(RollbackTarget.byDate(Instant.parse("2026-12-01T00:00:00Z")));
  }

  @Test
  void keyOf_keepsAnUnparseableIdentifierReadable() {
    assertThat(RollbackScopeLoader.keyOf("opaque").id()).isEqualTo("opaque");
    assertThat(RollbackScopeLoader.identifier(new ChangesetKey(DDL, "a.lee", "007")))
        .isEqualTo("ddl/changelog.yaml::007::a.lee");
  }

  private static ChangesetStatus status(String id, ChangesetState state) {
    return new ChangesetStatus(new ChangesetKey(DDL, "a.lee", id), new Checksum("LIQUIBASE", "9:" + id), state);
  }
}
