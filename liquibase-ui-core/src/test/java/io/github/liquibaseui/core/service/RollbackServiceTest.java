package io.github.liquibaseui.core.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.liquibaseui.core.domain.operation.ExecutionResult;
import io.github.liquibaseui.core.domain.operation.OperationPlan;
import io.github.liquibaseui.core.domain.operation.OperationType;
import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.error.ErrorCode;
import io.github.liquibaseui.core.port.MigrationEngine;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class RollbackServiceTest {

  @Test
  void planByTag_whenRollbackDefinitionMissing_throwsUnsupportedChangesetSemantics() {
    RollbackService service = new RollbackService(
        planner(),
        (connectionId, target) -> List.of(new RollbackService.RollbackCandidate("authors::1", false, true)),
        (connectionId, target) -> "ROLLBACK SQL"
    );

    assertThatThrownBy(() -> service.planByTag(ConnectionId.random(), "release-1"))
        .isInstanceOf(CoreException.class)
        .extracting(exception -> ((CoreException) exception).getCode())
        .isEqualTo(ErrorCode.UNSUPPORTED_CHANGESET_SEMANTICS);
  }

  @Test
  void planByDate_whenRollbackSupportMissing_throwsUnsupportedChangesetSemantics() {
    RollbackService service = new RollbackService(
        planner(),
        (connectionId, target) -> List.of(new RollbackService.RollbackCandidate("authors::2", true, false)),
        (connectionId, target) -> "ROLLBACK SQL"
    );

    assertThatThrownBy(() -> service.planByDate(ConnectionId.random(), Instant.parse("2026-08-30T11:00:00Z")))
        .isInstanceOf(CoreException.class)
        .extracting(exception -> ((CoreException) exception).getCode())
        .isEqualTo(ErrorCode.UNSUPPORTED_CHANGESET_SEMANTICS);
  }

  @Test
  void planByCount_whenValidRollbackCandidates_returnRollbackCountPlan() {
    RollbackService service = new RollbackService(
        planner(),
        (connectionId, target) -> List.of(
            new RollbackService.RollbackCandidate("authors::1", true, true),
            new RollbackService.RollbackCandidate("authors::2", true, true)
        ),
        (connectionId, target) -> "ROLLBACK COUNT 2"
    );

    OperationPlan plan = service.planByCount(ConnectionId.random(), 2);

    assertThat(plan.type()).isEqualTo(OperationType.ROLLBACK_COUNT);
    assertThat(plan.previewSql()).isEqualTo("ROLLBACK COUNT 2");
    assertThat(plan.eligibleChangesetCount()).isEqualTo(2);
  }

  private static OperationPlanner planner() {
    return new OperationPlanner(new NoopMigrationEngine(), () -> Instant.parse("2026-08-30T11:00:00Z"));
  }

  private static final class NoopMigrationEngine implements MigrationEngine {

    @Override
    public String preview(OperationPlan plan) {
      return plan.previewSql();
    }

    @Override
    public ExecutionResult execute(OperationPlan plan) {
      return new ExecutionResult(plan.id(), true, "ok", Instant.parse("2026-08-30T11:00:01Z"));
    }
  }
}
