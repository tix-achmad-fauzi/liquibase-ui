package io.github.liquibaseui.engine.liquibase.execution;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.liquibaseui.core.domain.operation.RollbackTarget;
import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.error.ErrorCode;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import liquibase.ContextExpression;
import liquibase.Labels;
import liquibase.changelog.ChangeSet;
import liquibase.changelog.RanChangeSet;
import org.junit.jupiter.api.Test;

class LiquibaseRollbackAdapterTest {

  private static final Instant T0 = Instant.parse("2026-12-09T10:00:00Z");

  private final List<RanChangeSet> applied = List.of(
      ran("1", 0, null),
      ran("2", 60, "release-1"),
      ran("3", 120, null),
      ran("4", 180, "release-2"),
      ran("5", 240, null)
  );

  @Test
  void covered_byTag_returnsChangesetsAfterTheLatestTagNewestFirst() {
    assertThat(ids(LiquibaseRollbackAdapter.covered(applied, RollbackTarget.byTag("release-1"))))
        .containsExactly("5", "4", "3");
    assertThat(ids(LiquibaseRollbackAdapter.covered(applied, RollbackTarget.byTag("RELEASE-2"))))
        .containsExactly("5");
  }

  @Test
  void covered_byTag_whenTagUnknown_failsWithValidationFailed() {
    assertThatThrownBy(() -> LiquibaseRollbackAdapter.covered(applied, RollbackTarget.byTag("nope")))
        .isInstanceOf(CoreException.class)
        .satisfies(failure -> assertThat(((CoreException) failure).getCode()).isEqualTo(ErrorCode.VALIDATION_FAILED));
  }

  @Test
  void covered_byCount_returnsLastNNewestFirstCappedAtApplied() {
    assertThat(ids(LiquibaseRollbackAdapter.covered(applied, RollbackTarget.byCount(2)))).containsExactly("5", "4");
    assertThat(ids(LiquibaseRollbackAdapter.covered(applied, RollbackTarget.byCount(9)))).hasSize(5).startsWith("5");
  }

  @Test
  void covered_byDate_returnsChangesetsExecutedStrictlyAfterNewestFirst() {
    assertThat(ids(LiquibaseRollbackAdapter.covered(applied, RollbackTarget.byDate(T0.plusSeconds(120)))))
        .containsExactly("5", "4");
    assertThat(LiquibaseRollbackAdapter.covered(applied, RollbackTarget.byDate(T0.plusSeconds(999)))).isEmpty();
  }

  private static List<String> ids(List<RanChangeSet> changeSets) {
    return changeSets.stream().map(RanChangeSet::getId).toList();
  }

  private static RanChangeSet ran(String id, long secondsAfterStart, String tag) {
    return new RanChangeSet("db/changelog.yaml", id, "lbui", null, Date.from(T0.plusSeconds(secondsAfterStart)), tag,
        ChangeSet.ExecType.EXECUTED, "", "", new ContextExpression(), new Labels(), "deployment");
  }
}
