package io.github.liquibaseui.core.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.liquibaseui.core.domain.operation.ExecutionResult;
import io.github.liquibaseui.core.domain.operation.OperationPlan;
import io.github.liquibaseui.core.domain.operation.OperationType;
import io.github.liquibaseui.core.domain.operation.RollbackTarget;
import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.error.ErrorCode;
import io.github.liquibaseui.core.port.MigrationEngine;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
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
    assertThat(plan.rollbackTarget()).isEqualTo(RollbackTarget.byCount(2));
  }

  @Test
  void planByTagAndDate_carryTheirTargetsToReaderGeneratorAndPlan() {
    List<RollbackTarget> seen = new java.util.ArrayList<>();
    RollbackService service = new RollbackService(
        planner(),
        (connectionId, target) -> {
          seen.add(target);
          return List.of(new RollbackService.RollbackCandidate("authors::1", true, true));
        },
        (connectionId, target) -> "ROLLBACK " + target.canonical()
    );
    Instant date = Instant.parse("2026-08-30T10:00:00Z");

    OperationPlan byTag = service.planByTag(ConnectionId.random(), " release-1 ");
    OperationPlan byDate = service.planByDate(ConnectionId.random(), date);

    assertThat(byTag.type()).isEqualTo(OperationType.ROLLBACK_TAG);
    assertThat(byTag.rollbackTarget()).isEqualTo(RollbackTarget.byTag("release-1"));
    assertThat(byTag.previewSql()).isEqualTo("ROLLBACK TAG:release-1");
    assertThat(byDate.type()).isEqualTo(OperationType.ROLLBACK_DATE);
    assertThat(byDate.rollbackTarget()).isEqualTo(RollbackTarget.byDate(date));
    assertThat(seen).containsExactly(RollbackTarget.byTag("release-1"), RollbackTarget.byDate(date));
  }

  @Test
  void scope_returnsTheReadersCandidatesForTheTarget_withoutPlanning_evenWhenSomeAreUnsupported() {
    List<RollbackTarget> seen = new java.util.ArrayList<>();
    List<String> generated = new java.util.ArrayList<>();
    RollbackService service = new RollbackService(
        planner(),
        (connectionId, target) -> {
          seen.add(target);
          return List.of(
              new RollbackService.RollbackCandidate("ddl/changelog.yaml::007::a.lee", true, true),
              new RollbackService.RollbackCandidate("ddl/changelog.yaml::006::a.lee", false, false)
          );
        },
        (connectionId, target) -> {
          generated.add(target.canonical());
          return "ROLLBACK SQL";
        }
    );

    List<RollbackService.RollbackCandidate> scope = service.scope(ConnectionId.random(), RollbackTarget.byCount(2));

    assertThat(scope).extracting(RollbackService.RollbackCandidate::identifier)
        .containsExactly("ddl/changelog.yaml::007::a.lee", "ddl/changelog.yaml::006::a.lee");
    assertThat(scope).extracting(RollbackService.RollbackCandidate::rollbackDefined).containsExactly(true, false);
    assertThat(seen).containsExactly(RollbackTarget.byCount(2));
    assertThat(generated).as("no preview SQL is generated for a scope").isEmpty();
  }

  @Test
  void scope_requiresConnectionAndTarget() {
    RollbackService service = new RollbackService(
        planner(), (connectionId, target) -> List.of(), (connectionId, target) -> "ROLLBACK SQL");

    assertThatThrownBy(() -> service.scope(null, RollbackTarget.byCount(1)))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> service.scope(ConnectionId.random(), null))
        .isInstanceOf(NullPointerException.class);
  }

  @Test
  void scopeWithSql_givesSqlToEligibleRowsOnly_keepsOrderAndNeverAsksForUnsupportedOnes() {
    RollbackService.RollbackCandidate newest = new RollbackService.RollbackCandidate("c::3::a", true, true);
    RollbackService.RollbackCandidate undefined = new RollbackService.RollbackCandidate("c::2::a", false, false);
    RollbackService.RollbackCandidate unsupported = new RollbackService.RollbackCandidate("c::1::a", true, false);
    Map<String, RollbackService.RollbackSqlResult> reply = new LinkedHashMap<>();
    reply.put("c::3::a", RollbackService.RollbackSqlResult.ofSql("DROP TABLE t3;"));
    reply.put("c::2::a", RollbackService.RollbackSqlResult.ofSql("SHOULD NOT SHOW"));
    reply.put("c::1::a", RollbackService.RollbackSqlResult.ofSql("SHOULD NOT SHOW"));
    RollbackService service = serviceWith(List.of(newest, undefined, unsupported), (connectionId, target) -> reply);

    List<RollbackService.RollbackCandidateSql> scope =
        service.scopeWithSql(ConnectionId.random(), RollbackTarget.byCount(3));

    assertThat(scope).extracting(RollbackService.RollbackCandidateSql::candidate)
        .containsExactly(newest, undefined, unsupported);
    assertThat(scope.get(0).sql()).contains("DROP TABLE t3;");
    assertThat(scope.get(0).error()).isEmpty();
    assertThat(scope.get(1).sql()).isEmpty();
    assertThat(scope.get(1).error()).isEmpty();
    assertThat(scope.get(2).sql()).isEmpty();
    assertThat(scope.get(2).error()).isEmpty();
  }

  @Test
  void scopeWithSql_whenNothingIsEligible_doesNotCallTheReader() {
    List<RollbackTarget> asked = new ArrayList<>();
    RollbackService service = serviceWith(
        List.of(new RollbackService.RollbackCandidate("c::1::a", false, false)),
        (connectionId, target) -> {
          asked.add(target);
          return Map.of();
        });

    List<RollbackService.RollbackCandidateSql> scope =
        service.scopeWithSql(ConnectionId.random(), RollbackTarget.byCount(1));

    assertThat(scope).hasSize(1);
    assertThat(asked).isEmpty();
  }

  @Test
  void scopeWithSql_whenOneRowFails_onlyThatRowCarriesItsErrorCode() {
    Map<String, RollbackService.RollbackSqlResult> reply = Map.of(
        "c::2::a", RollbackService.RollbackSqlResult.ofError(ErrorCode.CHANGELOG_INVALID),
        "c::1::a", RollbackService.RollbackSqlResult.ofSql("DROP TABLE t1;"));
    RollbackService service = serviceWith(
        List.of(new RollbackService.RollbackCandidate("c::2::a", true, true),
            new RollbackService.RollbackCandidate("c::1::a", true, true)),
        (connectionId, target) -> reply);

    List<RollbackService.RollbackCandidateSql> scope =
        service.scopeWithSql(ConnectionId.random(), RollbackTarget.byCount(2));

    assertThat(scope.get(0).sql()).isEmpty();
    assertThat(scope.get(0).error()).contains(ErrorCode.CHANGELOG_INVALID);
    assertThat(scope.get(1).sql()).contains("DROP TABLE t1;");
    assertThat(scope.get(1).error()).isEmpty();
  }

  @Test
  void scopeWithSql_whenReaderFailsAsAWhole_everyAskedRowCarriesTheCodeAndUnsupportedRowsStayEmpty() {
    RollbackService coreFailure = serviceWith(twoEligibleAndOneUndefined(), (connectionId, target) -> {
      throw new CoreException(ErrorCode.HOST_UNREACHABLE, "down");
    });
    RollbackService otherFailure = serviceWith(twoEligibleAndOneUndefined(), (connectionId, target) -> {
      throw new IllegalStateException("jdbc:postgresql://admin:secret@db/app");
    });

    List<RollbackService.RollbackCandidateSql> core =
        coreFailure.scopeWithSql(ConnectionId.random(), RollbackTarget.byCount(3));
    List<RollbackService.RollbackCandidateSql> other =
        otherFailure.scopeWithSql(ConnectionId.random(), RollbackTarget.byCount(3));

    assertThat(core).extracting(RollbackService.RollbackCandidateSql::error)
        .containsExactly(Optional.of(ErrorCode.HOST_UNREACHABLE), Optional.empty(),
            Optional.of(ErrorCode.HOST_UNREACHABLE));
    assertThat(other).extracting(RollbackService.RollbackCandidateSql::error)
        .containsExactly(Optional.of(ErrorCode.UNEXPECTED_ENGINE_ERROR), Optional.empty(),
            Optional.of(ErrorCode.UNEXPECTED_ENGINE_ERROR));
    assertThat(core).extracting(RollbackService.RollbackCandidateSql::sql).allMatch(Optional::isEmpty);
  }

  @Test
  void scopeWithSql_whenReaderOmitsAnEligibleRow_thatRowIsAnUnexpectedEngineError() {
    RollbackService service = serviceWith(
        List.of(new RollbackService.RollbackCandidate("c::1::a", true, true)),
        (connectionId, target) -> Map.of());

    List<RollbackService.RollbackCandidateSql> scope =
        service.scopeWithSql(ConnectionId.random(), RollbackTarget.byCount(1));

    assertThat(scope.get(0).error()).contains(ErrorCode.UNEXPECTED_ENGINE_ERROR);
  }

  @Test
  void scopeWithSql_withTheThreeArgumentConstructor_returnsCandidatesWithoutSql() {
    RollbackService service = new RollbackService(
        planner(),
        (connectionId, target) -> List.of(new RollbackService.RollbackCandidate("c::1::a", true, true)),
        (connectionId, target) -> "ROLLBACK SQL");

    List<RollbackService.RollbackCandidateSql> scope =
        service.scopeWithSql(ConnectionId.random(), RollbackTarget.byCount(1));

    assertThat(scope.get(0).sql()).isEmpty();
    assertThat(scope.get(0).error()).contains(ErrorCode.UNEXPECTED_ENGINE_ERROR);
  }

  @Test
  void scopeWithSql_doesNotChangeScopeOrPlanning() {
    RollbackService service = serviceWith(
        List.of(new RollbackService.RollbackCandidate("c::1::a", true, true)),
        (connectionId, target) -> Map.of("c::1::a", RollbackService.RollbackSqlResult.ofSql("DROP TABLE t1;")));

    assertThat(service.scope(ConnectionId.random(), RollbackTarget.byCount(1)))
        .containsExactly(new RollbackService.RollbackCandidate("c::1::a", true, true));
    assertThat(service.planByCount(ConnectionId.random(), 1).previewSql()).isEqualTo("ROLLBACK SQL");
  }

  @Test
  void rollbackSqlResult_requiresExactlyOneOfSqlOrError() {
    assertThatThrownBy(() -> new RollbackService.RollbackSqlResult(Optional.empty(), Optional.empty()))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new RollbackService.RollbackSqlResult(Optional.of("x"), Optional.of(ErrorCode.LOCKED)))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> RollbackService.RollbackSqlResult.ofSql(null)).isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> RollbackService.RollbackSqlResult.ofError(null)).isInstanceOf(NullPointerException.class);
  }

  @Test
  void rollbackCandidateSql_rejectsSqlTogetherWithError() {
    RollbackService.RollbackCandidate candidate = new RollbackService.RollbackCandidate("c::1::a", true, true);

    assertThatThrownBy(() -> new RollbackService.RollbackCandidateSql(
        candidate, Optional.of("x"), Optional.of(ErrorCode.LOCKED)))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new RollbackService.RollbackCandidateSql(null, Optional.empty(), Optional.empty()))
        .isInstanceOf(NullPointerException.class);
  }

  private static List<RollbackService.RollbackCandidate> twoEligibleAndOneUndefined() {
    return List.of(
        new RollbackService.RollbackCandidate("c::3::a", true, true),
        new RollbackService.RollbackCandidate("c::2::a", false, false),
        new RollbackService.RollbackCandidate("c::1::a", true, true));
  }

  private static RollbackService serviceWith(
      List<RollbackService.RollbackCandidate> candidates,
      RollbackService.RollbackSqlReader sqlReader
  ) {
    return new RollbackService(
        planner(), (connectionId, target) -> candidates, (connectionId, target) -> "ROLLBACK SQL", sqlReader);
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
