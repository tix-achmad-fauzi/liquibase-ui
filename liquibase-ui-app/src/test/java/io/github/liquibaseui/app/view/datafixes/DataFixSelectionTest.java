package io.github.liquibaseui.app.view.datafixes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.liquibaseui.app.view.datafixes.DataFixLoader.Row;
import io.github.liquibaseui.app.view.datafixes.DataFixLoader.State;
import io.github.liquibaseui.core.domain.changelog.ChangesetKey;
import io.github.liquibaseui.core.domain.changelog.Checksum;
import io.github.liquibaseui.core.domain.changelog.NormalizedChangeset;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** A selection is always the next pending data fixes, so what is shown selected is what runs. */
class DataFixSelectionTest {

  private final Row applied = row(0, State.APPLIED);
  private final Row first = row(1, State.PENDING);
  private final Row failed = row(2, State.FAILED);
  private final Row second = row(3, State.PENDING);
  private final Row third = row(4, State.PENDING);
  private final DataFixSelection selection = new DataFixSelection(List.of(applied, first, failed, second, third));

  @Test
  void startsEmpty_andCountsOnlyPendingFixes() {
    assertThat(selection.count()).isZero();
    assertThat(selection.pendingCount()).isEqualTo(3);
    assertThat(selection.isSelected(first)).isFalse();
  }

  @Test
  void tickingAFix_selectsEveryPendingFixBeforeIt() {
    selection.set(second, true);

    assertThat(selection.count()).isEqualTo(2);
    assertThat(selection.isSelected(first)).isTrue();
    assertThat(selection.isSelected(second)).isTrue();
    assertThat(selection.isSelected(third)).isFalse();
    assertThat(selection.isSelected(applied)).isFalse();
    assertThat(selection.isSelected(failed)).isFalse();
  }

  @Test
  void untickingAFix_deselectsEveryFixAfterIt() {
    selection.set(third, true);

    selection.set(second, false);

    assertThat(selection.count()).isEqualTo(1);
    assertThat(selection.isSelected(first)).isTrue();
    assertThat(selection.isSelected(third)).isFalse();

    selection.set(first, false);
    assertThat(selection.count()).isZero();
  }

  @Test
  void tickingAnEarlierFix_keepsTheLongerSelection() {
    selection.set(third, true);

    selection.set(first, true);

    assertThat(selection.count()).isEqualTo(3);
  }

  @Test
  void appliedOrFailedFixes_cannotBeSelected() {
    assertThatThrownBy(() -> selection.set(applied, true)).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> selection.set(failed, true)).isInstanceOf(IllegalArgumentException.class);
    assertThat(DataFixSelection.empty().count()).isZero();
  }

  private static Row row(int index, State state) {
    NormalizedChangeset changeset = new NormalizedChangeset(index,
        new ChangesetKey(Path.of("dml/changelog.yaml"), "p.mehta", "fix-" + index),
        new Checksum("LIQUIBASE", "9:" + index), Set.of(), Set.of(), false, "sql", false);
    return new Row(changeset, state);
  }
}
