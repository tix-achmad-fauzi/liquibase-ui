package io.github.liquibaseui.core.domain.operation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.liquibaseui.core.domain.changelog.ChangesetKey;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class PromotionGateResultTest {

  @Test
  void allow_whenCalled_setsAllowedStateAndEligibleCount() {
    ChangesetKey key = new ChangesetKey(Path.of("changelog.xml"), "demo", "1");
    PromotionGateResult result = PromotionGateResult.allow(List.of(key), Map.of(key, "ok"));

    assertThat(result.allowed()).isTrue();
    assertThat(result.eligibleCount()).isEqualTo(1);
    assertThat(result.blockingReason()).isNull();
  }

  @Test
  void block_whenReasonIsMissing_throwsError() {
    assertThatThrownBy(() -> PromotionGateResult.block(
        " ",
        List.of(),
        List.of(),
        Map.of()
    )).isInstanceOf(IllegalArgumentException.class);
  }
}
