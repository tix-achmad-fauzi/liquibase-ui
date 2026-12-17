package io.github.liquibaseui.core.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.liquibaseui.core.domain.operation.ExecutionResult;
import io.github.liquibaseui.core.domain.operation.OperationPlan;
import io.github.liquibaseui.core.domain.operation.OperationFingerprint;
import io.github.liquibaseui.core.domain.operation.OperationType;
import io.github.liquibaseui.core.domain.operation.RollbackTarget;
import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.error.ErrorCode;
import io.github.liquibaseui.core.port.ClockPort;
import io.github.liquibaseui.core.port.MigrationEngine;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class OperationPlannerTest {

  @Test
  void planDmlUpdate_whenCalled_usesDmlOperationTypeAndTables() {
    OperationPlanner planner = new OperationPlanner(new NoopMigrationEngine(), fixedClock());
    OperationPlan plan = planner.planDmlUpdate(ConnectionId.random(), "UPDATE demo SET active=true;");

    assertThat(plan.type()).isEqualTo(OperationType.DML_UPDATE);
    assertThat(plan.trackingTableName()).isEqualTo("DATABASECHANGELOG_DML");
    assertThat(plan.lockTableName()).isEqualTo("DATABASECHANGELOGLOCK_DML");
  }

  @Test
  void planUpdate_whenPreviewGenerated_recomputesFingerprintFromGeneratedSql() {
    OperationPlanner planner = new OperationPlanner(new PreviewEngine(), fixedClock());
    OperationPlan plan = planner.planUpdate(ConnectionId.random());

    assertThat(plan.previewSql()).isEqualTo("ALTER TABLE demo ADD COLUMN created_at TIMESTAMP;");
    assertThat(plan.fingerprint()).hasSize(64);
  }

  @Test
  void planPromotion_previewsTheEligibleCount_andFingerprintsTheGeneratedSql() {
    List<OperationPlan> previewed = new ArrayList<>();
    MigrationEngine engine = new NoopMigrationEngine() {
      @Override
      public String preview(OperationPlan plan) {
        previewed.add(plan);
        return "-- update-count " + plan.eligibleChangesetCount() + "\nCREATE TABLE shipments (id BIGINT);";
      }
    };
    OperationPlanner planner = new OperationPlanner(engine, fixedClock());
    ConnectionId connectionId = ConnectionId.random();

    OperationPlan plan = planner.planPromotion(connectionId, 3, null);

    assertThat(previewed).singleElement().satisfies(provisional -> {
      assertThat(provisional.type()).isEqualTo(OperationType.DDL_PROMOTION);
      assertThat(provisional.eligibleChangesetCount()).isEqualTo(3);
      assertThat(provisional.id()).isEqualTo(plan.id());
    });
    assertThat(plan.type()).isEqualTo(OperationType.DDL_PROMOTION);
    assertThat(plan.connectionId()).isEqualTo(connectionId);
    assertThat(plan.eligibleChangesetCount()).isEqualTo(3);
    assertThat(plan.previewSql()).startsWith("-- update-count 3");
    assertThat(plan.trackingTableName()).isEqualTo("DATABASECHANGELOG");
    assertThat(plan.overrideReason()).isNull();
    assertThat(plan.previewOpened()).isFalse();
    assertThat(plan.fingerprint()).isEqualTo(OperationFingerprint.fromCore(
        plan.id(), connectionId, plan.type(), plan.previewSql(), plan.createdAt()).value());
  }

  @Test
  void planPromotion_carriesTheOverrideReason_andRejectsNegativeCounts() {
    OperationPlanner planner = new OperationPlanner(new PreviewEngine(), fixedClock());

    OperationPlan plan = planner.planPromotion(ConnectionId.random(), 5, "  Hotfix approved in CAB-1234  ");

    assertThat(plan.overrideReason()).isEqualTo("Hotfix approved in CAB-1234");
    assertThat(plan.eligibleChangesetCount()).isEqualTo(5);
    assertThatThrownBy(() -> planner.planPromotion(ConnectionId.random(), -1, null))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> planner.planPromotion(null, 1, null))
        .isInstanceOf(NullPointerException.class);
  }

  @Test
  void planPromotion_whenTagSet_carriesItIntoThePreviewAndTheFingerprint() {
    List<OperationPlan> previewed = new ArrayList<>();
    MigrationEngine engine = new NoopMigrationEngine() {
      @Override
      public String preview(OperationPlan plan) {
        previewed.add(plan);
        return "CREATE TABLE shipments (id BIGINT);";
      }
    };
    OperationPlanner planner = new OperationPlanner(engine, fixedClock());
    ConnectionId connectionId = ConnectionId.random();

    OperationPlan plan = planner.planPromotion(connectionId, 1, null, "  release/1.0_rc-1  ");

    assertThat(previewed).singleElement()
        .satisfies(provisional -> assertThat(provisional.promotionTag()).isEqualTo("release/1.0_rc-1"));
    assertThat(plan.promotionTag()).isEqualTo("release/1.0_rc-1");
    assertThat(plan.withEligibleChangesetCount(2).promotionTag()).isEqualTo("release/1.0_rc-1");
    assertThat(plan.fingerprint())
        .isEqualTo(tagFingerprint(plan, "release/1.0_rc-1"))
        .isNotEqualTo(tagFingerprint(plan, "release-2"))
        .isNotEqualTo(tagFingerprint(plan, null));
  }

  @Test
  void planPromotion_whenTagNullOrBlank_keepsTheUntaggedFingerprint() {
    OperationPlanner planner = new OperationPlanner(new PreviewEngine(), fixedClock());

    for (String tag : new String[] {null, "", "   "}) {
      OperationPlan plan = planner.planPromotion(ConnectionId.random(), 1, null, tag);

      assertThat(plan.promotionTag()).isNull();
      assertThat(plan.fingerprint()).isEqualTo(OperationFingerprint.fromCore(
          plan.id(), plan.connectionId(), plan.type(), plan.previewSql(), plan.createdAt()).value());
    }
  }

  @Test
  void planPromotion_whenTagInvalid_throwsValidationErrorBeforePreview() {
    OperationPlanner planner = new OperationPlanner(new NoopMigrationEngine() {
      @Override
      public String preview(OperationPlan plan) {
        throw new AssertionError("preview must not run");
      }
    }, fixedClock());

    for (String tag : new String[] {"rel 1", "-release", ".release", "tag|x", "a".repeat(101)}) {
      assertThatThrownBy(() -> planner.planPromotion(ConnectionId.random(), 1, null, tag))
          .isInstanceOfSatisfying(CoreException.class,
              exception -> assertThat(exception.getCode()).isEqualTo(ErrorCode.VALIDATION_FAILED));
    }
    assertThat(OperationPlan.isValidPromotionTag("a".repeat(100))).isTrue();
  }

  private static String tagFingerprint(OperationPlan plan, String tag) {
    return OperationFingerprint.fromCore(plan.id(), plan.connectionId(), plan.type(), plan.previewSql(),
        plan.createdAt(), null, tag).value();
  }

  @Test
  void planDmlUpdateWithCount_previewsTheNextPendingCountOnDmlTables() {
    List<OperationPlan> previewed = new ArrayList<>();
    MigrationEngine engine = new NoopMigrationEngine() {
      @Override
      public String preview(OperationPlan plan) {
        previewed.add(plan);
        return "-- update-count " + plan.eligibleChangesetCount() + " on " + plan.trackingTableName();
      }
    };
    OperationPlanner planner = new OperationPlanner(engine, fixedClock());
    ConnectionId connectionId = ConnectionId.random();

    OperationPlan plan = planner.planDmlUpdate(connectionId, 2);

    assertThat(previewed).singleElement().satisfies(provisional -> {
      assertThat(provisional.type()).isEqualTo(OperationType.DML_UPDATE);
      assertThat(provisional.eligibleChangesetCount()).isEqualTo(2);
    });
    assertThat(plan.type()).isEqualTo(OperationType.DML_UPDATE);
    assertThat(plan.eligibleChangesetCount()).isEqualTo(2);
    assertThat(plan.trackingTableName()).isEqualTo("DATABASECHANGELOG_DML");
    assertThat(plan.lockTableName()).isEqualTo("DATABASECHANGELOGLOCK_DML");
    assertThat(plan.previewSql()).isEqualTo("-- update-count 2 on DATABASECHANGELOG_DML");
    assertThat(plan.overrideReason()).isNull();
    assertThat(plan.fingerprint()).isEqualTo(OperationFingerprint.fromCore(
        plan.id(), connectionId, plan.type(), plan.previewSql(), plan.createdAt()).value());
  }

  @Test
  void planDmlUpdateWithCount_requiresAtLeastOne() {
    OperationPlanner planner = new OperationPlanner(new PreviewEngine(), fixedClock());

    assertThatThrownBy(() -> planner.planDmlUpdate(ConnectionId.random(), 0))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> planner.planDmlUpdate(null, 1)).isInstanceOf(NullPointerException.class);
  }

  @Test
  void planRollback_carriesTargetAndFingerprintCoversIt() {
    OperationPlanner planner = new OperationPlanner(new NoopMigrationEngine(), fixedClock());
    ConnectionId connectionId = ConnectionId.random();

    OperationPlan plan = planner.planRollback(connectionId, RollbackTarget.byCount(2), "ROLLBACK SQL");

    assertThat(plan.type()).isEqualTo(OperationType.ROLLBACK_COUNT);
    assertThat(plan.rollbackTargetOptional()).contains(RollbackTarget.byCount(2));
    String withoutTarget = OperationFingerprint.fromCore(
        plan.id(), connectionId, plan.type(), plan.previewSql(), plan.createdAt()).value();
    String otherTarget = OperationFingerprint.fromCore(
        plan.id(), connectionId, plan.type(), plan.previewSql(), plan.createdAt(), RollbackTarget.byCount(3)).value();
    assertThat(plan.fingerprint()).isNotEqualTo(withoutTarget).isNotEqualTo(otherTarget);
    assertThat(plan.withEligibleChangesetCount(2).rollbackTarget()).isEqualTo(RollbackTarget.byCount(2));
  }

  @Test
  void planRollbackByTag_whenCalled_usesRollbackTagTypeAndDefaultTables() {
    OperationPlanner planner = new OperationPlanner(new NoopMigrationEngine(), fixedClock());
    OperationPlan plan = planner.planRollbackByTag(ConnectionId.random(), "rollback SQL");

    assertThat(plan.type()).isEqualTo(OperationType.ROLLBACK_TAG);
    assertThat(plan.trackingTableName()).isEqualTo("DATABASECHANGELOG");
    assertThat(plan.lockTableName()).isEqualTo("DATABASECHANGELOGLOCK");
  }

  @Test
  void planReleaseLock_whenProtected_setsReleaseOperationWithProtectedFlag() {
    OperationPlanner planner = new OperationPlanner(new NoopMigrationEngine(), fixedClock());
    OperationPlan plan = planner.planReleaseLock(
        ConnectionId.random(),
        Instant.parse("2026-08-30T11:00:00Z"),
        true
    );

    assertThat(plan.type()).isEqualTo(OperationType.RELEASE_LOCK);
    assertThat(plan.protectedEnvironment()).isTrue();
  }

  private static ClockPort fixedClock() {
    return () -> Instant.parse("2026-08-30T11:00:00Z");
  }

  private static class NoopMigrationEngine implements MigrationEngine {

    @Override
    public String preview(OperationPlan plan) {
      return plan.previewSql();
    }

    @Override
    public ExecutionResult execute(OperationPlan plan) {
      return new ExecutionResult(plan.id(), true, "ok", Instant.parse("2026-08-30T11:00:01Z"));
    }
  }

  private static final class PreviewEngine extends NoopMigrationEngine {
    @Override
    public String preview(OperationPlan plan) {
      return "ALTER TABLE demo ADD COLUMN created_at TIMESTAMP;";
    }
  }
}
