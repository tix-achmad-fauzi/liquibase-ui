package io.github.liquibaseui.app.ui;

import static org.assertj.core.api.Assertions.assertThat;

import com.vaadin.flow.component.badge.BadgeVariant;
import io.github.liquibaseui.app.ui.StatusChip.Kind;
import io.github.liquibaseui.core.domain.changelog.ChangesetState;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

class StatusChipKindTest {

  @Test
  void everyChangesetState_hasAKind() {
    for (ChangesetState state : ChangesetState.values()) {
      assertThat(Kind.fromState(state.name()).name()).isEqualTo(state.name());
    }
  }

  @Test
  void unknownOrMissingState_isUnavailable() {
    assertThat(Kind.fromState("UNAVAILABLE")).isEqualTo(Kind.UNAVAILABLE);
    assertThat(Kind.fromState("something-new")).isEqualTo(Kind.UNAVAILABLE);
    assertThat(Kind.fromState(null)).isEqualTo(Kind.UNAVAILABLE);
    assertThat(Kind.fromState(" deployed ")).isEqualTo(Kind.DEPLOYED);
  }

  @Test
  void failuresAndSuccessUseTheirAuraVariants() {
    assertThat(Kind.DEPLOYED.variants()).containsExactly(BadgeVariant.SUCCESS);
    assertThat(Kind.FAILED.variants()).containsExactly(BadgeVariant.ERROR);
    assertThat(Kind.CHECKSUM_DRIFT.variants()).containsExactly(BadgeVariant.WARNING);
    assertThat(Arrays.stream(Kind.values()).map(Kind::labelKey)).allMatch(key -> key.startsWith("chip.state."));
  }

  @Test
  void everyKind_rendersAChipCarryingItsDataStateForTheTintRules() {
    for (Kind kind : Kind.values()) {
      StatusChip chip = new StatusChip(kind);
      assertThat(chip.getElement().getAttribute("data-state")).isEqualTo(kind.name());
      assertThat(chip.getClassNames()).contains("lbui-chip");
      assertThat(chip.kind()).isEqualTo(kind);
    }
  }
}
