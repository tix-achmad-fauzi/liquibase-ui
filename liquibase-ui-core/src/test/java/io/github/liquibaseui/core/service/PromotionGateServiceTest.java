package io.github.liquibaseui.core.service;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.liquibaseui.core.domain.changelog.Checksum;
import io.github.liquibaseui.core.domain.changelog.ChangesetKey;
import io.github.liquibaseui.core.domain.changelog.NormalizedChangeset;
import io.github.liquibaseui.core.domain.operation.PromotionGateResult;
import io.github.liquibaseui.core.port.DatabaseStateReader;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class PromotionGateServiceTest {

  private final PromotionGateService gateService = new PromotionGateService();

  @Test
  void evaluate_whenLowestRank_returnsAllTargetPendingAsEligible() {
    NormalizedChangeset first = changeset("001", "8:1");
    NormalizedChangeset second = changeset("002", "8:2");

    PromotionGateResult result = gateService.evaluate(
        List.of(first, second),
        List.of(),
        List.of(status("001", "8:1")),
        true,
        false,
        null
    );

    assertThat(result.allowed()).isTrue();
    assertThat(result.eligibleChangesets()).containsExactly(second.key());
  }

  @Test
  void evaluate_whenPredecessorHasGap_blocksAtFirstMissingChangeset() {
    NormalizedChangeset first = changeset("001", "8:1");
    NormalizedChangeset second = changeset("002", "8:2");

    PromotionGateResult result = gateService.evaluate(
        List.of(first, second),
        List.of(status("001", "8:1")),
        List.of(),
        false,
        false,
        null
    );

    assertThat(result.allowed()).isFalse();
    assertThat(result.blockingReason()).startsWith("GAP:");
    assertThat(result.blockedChangesets()).containsExactly(second.key());
  }

  @Test
  void evaluate_whenPredecessorChecksumDiffers_blocksWithChecksumDrift() {
    NormalizedChangeset first = changeset("001", "8:NEW");

    PromotionGateResult result = gateService.evaluate(
        List.of(first),
        List.of(status("001", "8:OLD")),
        List.of(),
        false,
        false,
        null
    );

    assertThat(result.allowed()).isFalse();
    assertThat(result.blockingReason()).startsWith("CHECKSUM_DRIFT:");
  }

  @Test
  void evaluate_whenTargetAlreadyDrifted_blocksImmediately() {
    NormalizedChangeset first = changeset("001", "8:NEW");

    PromotionGateResult result = gateService.evaluate(
        List.of(first),
        List.of(status("001", "8:NEW")),
        List.of(status("001", "8:OLD")),
        false,
        false,
        null
    );

    assertThat(result.allowed()).isFalse();
    assertThat(result.blockingReason()).startsWith("TARGET_CHECKSUM_DRIFT:");
  }

  @Test
  void evaluate_whenOverrideRequestedWithReason_allowsExecutionPastGap() {
    NormalizedChangeset first = changeset("001", "8:1");
    NormalizedChangeset second = changeset("002", "8:2");

    PromotionGateResult result = gateService.evaluate(
        List.of(first, second),
        List.of(status("001", "8:1")),
        List.of(),
        false,
        true,
        "Emergency promotion approved by release lead"
    );

    assertThat(result.allowed()).isTrue();
    assertThat(result.overrideApplied()).isTrue();
    assertThat(result.eligibleChangesets()).containsExactly(first.key(), second.key());
  }

  @Test
  void evaluate_whenPredecessorOnlyHasChangesetPending_blocksWithGap() {
    NormalizedChangeset first = changeset("001", "8:1");

    PromotionGateResult result = gateService.evaluate(
        List.of(first),
        List.of(pending("001", "8:1")),
        List.of(),
        false,
        false,
        null
    );

    assertThat(result.allowed()).as("pending on the predecessor is not deployed there").isFalse();
    assertThat(result.blockingReason()).startsWith("GAP:");
  }

  @Test
  void evaluate_whenTargetOnlyHasChangesetPending_keepsItEligible() {
    NormalizedChangeset first = changeset("001", "8:1");

    PromotionGateResult result = gateService.evaluate(
        List.of(first),
        List.of(),
        List.of(pending("001", "8:1")),
        true,
        false,
        null
    );

    assertThat(result.eligibleChangesets()).containsExactly(first.key());
  }

  private static DatabaseStateReader.ChangesetStatus pending(String id, String checksum) {
    return new DatabaseStateReader.ChangesetStatus(
        new ChangesetKey(Path.of("changelog.xml"), "demo", id),
        new Checksum("LIQUIBASE", checksum),
        io.github.liquibaseui.core.domain.changelog.ChangesetState.PENDING
    );
  }

  private static NormalizedChangeset changeset(String id, String checksum) {
    return new NormalizedChangeset(
        Integer.parseInt(id),
        new ChangesetKey(Path.of("changelog.xml"), "demo", id),
        new Checksum("LIQUIBASE", checksum),
        Set.of(),
        Set.of(),
        true
    );
  }

  private static DatabaseStateReader.ChangesetStatus status(String id, String checksum) {
    return new DatabaseStateReader.ChangesetStatus(
        new ChangesetKey(Path.of("changelog.xml"), "demo", id),
        new Checksum("LIQUIBASE", checksum),
        io.github.liquibaseui.core.domain.changelog.ChangesetState.DEPLOYED
    );
  }
}
