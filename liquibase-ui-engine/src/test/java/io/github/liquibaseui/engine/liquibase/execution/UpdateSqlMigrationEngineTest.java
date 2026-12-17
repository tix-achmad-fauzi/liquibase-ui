package io.github.liquibaseui.engine.liquibase.execution;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.liquibaseui.core.domain.operation.OperationId;
import io.github.liquibaseui.core.domain.operation.OperationPlan;
import io.github.liquibaseui.core.domain.operation.OperationType;
import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.error.ErrorCode;
import io.github.liquibaseui.core.port.ClockPort;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class UpdateSqlMigrationEngineTest {

  @Test
  void execute_whenUpdateRunnerSucceeds_returnsSuccessResult() {
    ClockPort clock = () -> Instant.parse("2026-08-30T13:00:00Z");
    UpdateSqlMigrationEngine engine = new UpdateSqlMigrationEngine(
        id -> "SELECT 1;",
        (connectionId, operationType, eligibleCount, trackingTableName, lockTableName) -> {
        },
        clock
    );

    var result = engine.execute(plan(clock));
    assertThat(result.success()).isTrue();
    assertThat(result.message()).contains("completed");
  }

  @Test
  void execute_whenUpdateRunnerFails_throwsTypedCoreException() {
    ClockPort clock = () -> Instant.parse("2026-08-30T13:00:00Z");
    UpdateSqlMigrationEngine engine = new UpdateSqlMigrationEngine(
        id -> "SELECT 1;",
        (connectionId, operationType, eligibleCount, trackingTableName, lockTableName) -> {
          throw new IllegalStateException("boom");
        },
        clock
    );

    assertThatThrownBy(() -> engine.execute(plan(clock)))
        .isInstanceOf(CoreException.class)
        .extracting("code")
        .isEqualTo(ErrorCode.UNEXPECTED_ENGINE_ERROR);
  }

  @Test
  void execute_whenPromotionHasNoEligibleChangesets_returnsNoOpWithoutTag() {
    ClockPort clock = () -> Instant.parse("2026-08-30T13:00:00Z");
    AtomicReference<String> writtenTag = new AtomicReference<>();
    UpdateSqlMigrationEngine engine = new UpdateSqlMigrationEngine(
        id -> "SELECT 1;",
        (connectionId, operationType, eligibleCount, trackingTableName, lockTableName) -> {
          throw new IllegalStateException("should not execute");
        },
        (connectionId, tagName) -> writtenTag.set(tagName),
        clock
    );

    OperationPlan noOpPlan = plan(clock).withEligibleChangesetCount(0);
    noOpPlan = new OperationPlan(
        noOpPlan.id(),
        noOpPlan.connectionId(),
        OperationType.DDL_PROMOTION,
        noOpPlan.previewSql(),
        noOpPlan.createdAt(),
        noOpPlan.expiresAt(),
        noOpPlan.fingerprint(),
        noOpPlan.previewOpened(),
        noOpPlan.protectedEnvironment(),
        noOpPlan.trackingTableName(),
        noOpPlan.lockTableName(),
        noOpPlan.overrideReason(),
        noOpPlan.eligibleChangesetCount()
    );

    var result = engine.execute(noOpPlan);

    assertThat(result.success()).isTrue();
    assertThat(result.message()).contains("No eligible changesets");
    assertThat(writtenTag.get()).isNull();
  }

  @Test
  void execute_whenDmlUsesDdlTrackingTable_failsClosed() {
    ClockPort clock = () -> Instant.parse("2026-08-30T13:00:00Z");
    UpdateSqlMigrationEngine engine = new UpdateSqlMigrationEngine(
        id -> "SELECT 1;",
        (connectionId, operationType, eligibleCount, trackingTableName, lockTableName) -> {
        },
        clock
    );
    OperationPlan invalidDmlPlan = new OperationPlan(
        OperationId.random(),
        ConnectionId.random(),
        OperationType.DML_UPDATE,
        "UPDATE demo SET active=true;",
        Instant.parse("2026-08-30T12:50:00Z"),
        Instant.parse("2026-08-30T13:10:00Z"),
        "fingerprint",
        true,
        false,
        "DATABASECHANGELOG",
        "DATABASECHANGELOGLOCK",
        null,
        1
    );

    assertThatThrownBy(() -> engine.execute(invalidDmlPlan))
        .isInstanceOf(CoreException.class)
        .extracting("code")
        .isEqualTo(ErrorCode.VALIDATION_FAILED);
  }

  @Test
  void execute_whenDmlPlanIsValid_usesDmlTrackingTablesOnly() {
    ClockPort clock = () -> Instant.parse("2026-08-30T13:00:00Z");
    AtomicReference<String> trackingTable = new AtomicReference<>();
    AtomicReference<String> lockTable = new AtomicReference<>();
    AtomicInteger callCount = new AtomicInteger();
    UpdateSqlMigrationEngine engine = new UpdateSqlMigrationEngine(
        id -> "SELECT 1;",
        (connectionId, operationType, eligibleCount, trackingTableName, lockTableName) -> {
          callCount.incrementAndGet();
          trackingTable.set(trackingTableName);
          lockTable.set(lockTableName);
        },
        clock
    );
    OperationPlan plan = new OperationPlan(
        OperationId.random(),
        ConnectionId.random(),
        OperationType.DML_UPDATE,
        "UPDATE demo SET active=true;",
        Instant.parse("2026-08-30T12:50:00Z")
    ).withEligibleChangesetCount(1);

    var result = engine.execute(plan);

    assertThat(result.success()).isTrue();
    assertThat(callCount.get()).isEqualTo(1);
    assertThat(trackingTable.get()).isEqualTo("DATABASECHANGELOG_DML");
    assertThat(lockTable.get()).isEqualTo("DATABASECHANGELOGLOCK_DML");
  }

  @Test
  void preview_whenTagIsNew_appendsTheTagComment() {
    UpdateSqlMigrationEngine engine = taggingEngine(new ArrayList<>(), new ArrayList<>(), false);

    assertThat(engine.preview(promotion("release-1")))
        .isEqualTo("SELECT 1;\n-- liquibase-ui: tag \"release-1\" will be applied after the update\n");
    assertThat(engine.preview(promotion(null))).isEqualTo("SELECT 1;");
  }

  @Test
  void previewAndExecute_whenTagExists_throwTagExistsWithoutUpdating() {
    List<String> updates = new ArrayList<>();
    List<String> tags = new ArrayList<>();
    UpdateSqlMigrationEngine engine = taggingEngine(updates, tags, true);

    assertThatThrownBy(() -> engine.preview(promotion("release-1")))
        .isInstanceOf(CoreException.class).extracting("code").isEqualTo(ErrorCode.TAG_EXISTS);
    assertThatThrownBy(() -> engine.execute(promotion("release-1")))
        .isInstanceOf(CoreException.class).extracting("code").isEqualTo(ErrorCode.TAG_EXISTS);
    assertThat(updates).isEmpty();
    assertThat(tags).isEmpty();
  }

  @Test
  void execute_whenPromotionHasTag_writesItAndReportsIt() {
    List<String> tags = new ArrayList<>();

    var result = taggingEngine(new ArrayList<>(), tags, false).execute(promotion("release-1"));

    assertThat(tags).containsExactly("release-1");
    assertThat(result.message()).isEqualTo("Liquibase update completed; tagged release-1");
  }

  @Test
  void execute_whenPromotionHasNoTag_writesTheAutomaticTag() {
    List<String> tags = new ArrayList<>();
    OperationPlan plan = promotion(null);

    var result = taggingEngine(new ArrayList<>(), tags, true).execute(plan);

    assertThat(tags).singleElement().asString()
        .startsWith("liquibase-ui/" + plan.connectionId().value() + "/");
    assertThat(result.message()).isEqualTo("Liquibase update completed; tagged " + tags.getFirst());
  }

  @Test
  void preview_whenNoTagCheckerWired_refusesATaggedPlan() {
    UpdateSqlMigrationEngine engine = new UpdateSqlMigrationEngine(
        id -> "SELECT 1;",
        (connectionId, operationType, eligibleCount, trackingTableName, lockTableName) -> {
        },
        () -> Instant.parse("2026-08-30T13:00:00Z")
    );

    assertThatThrownBy(() -> engine.preview(promotion("release-1")))
        .isInstanceOf(CoreException.class).extracting("code").isEqualTo(ErrorCode.VALIDATION_FAILED);
  }

  private static UpdateSqlMigrationEngine taggingEngine(List<String> updates, List<String> tags, boolean tagExists) {
    return new UpdateSqlMigrationEngine(
        id -> "SELECT 1;",
        (connectionId, operationType, eligibleCount, trackingTableName, lockTableName) ->
            updates.add(trackingTableName),
        (connectionId, tagName) -> tags.add(tagName),
        (connectionId, tagName) -> tagExists,
        () -> Instant.parse("2026-08-30T13:00:00Z")
    );
  }

  private static OperationPlan promotion(String tag) {
    return new OperationPlan(OperationId.random(), ConnectionId.random(), OperationType.DDL_PROMOTION,
        "SELECT 1;", Instant.parse("2026-08-30T12:50:00Z"))
        .withEligibleChangesetCount(1)
        .withPromotionTag(tag);
  }

  private static OperationPlan plan(ClockPort clockPort) {
    return new OperationPlan(
        OperationId.random(),
        ConnectionId.random(),
        OperationType.DDL_UPDATE,
        "SELECT 1;",
        clockPort.now()
    );
  }
}
