package io.github.liquibaseui.app.view.changelogs;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.liquibaseui.core.domain.changelog.ChangesetKey;
import io.github.liquibaseui.core.domain.changelog.Checksum;
import io.github.liquibaseui.core.domain.changelog.NormalizedChangeset;
import java.nio.file.Path;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ChangelogCardContextsTest {

  @Test
  void emptyExpression_meansNoContexts() {
    assertThat(ChangelogCard.contexts(changeset(Set.of("()")))).isEmpty();
    assertThat(ChangelogCard.contexts(changeset(Set.of()))).isEmpty();
  }

  @Test
  void expression_isSplitIntoSortedNames() {
    assertThat(ChangelogCard.contexts(changeset(Set.of("(staging), (production)"))))
        .containsExactly("production", "staging");
    assertThat(ChangelogCard.contexts(changeset(Set.of("production")))).containsExactly("production");
  }

  private static NormalizedChangeset changeset(Set<String> contexts) {
    return new NormalizedChangeset(0, new ChangesetKey(Path.of("dml/a.yaml"), "p.mehta", "1"),
        new Checksum("LIQUIBASE", "9:a"), contexts, Set.of(), false);
  }
}
