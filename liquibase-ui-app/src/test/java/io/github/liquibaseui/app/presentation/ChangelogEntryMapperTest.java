package io.github.liquibaseui.app.presentation;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.liquibaseui.core.domain.changelog.ChangesetKey;
import io.github.liquibaseui.core.domain.changelog.Checksum;
import io.github.liquibaseui.core.domain.changelog.NormalizedChangeset;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ChangelogEntryMapperTest {

  @Test
  void toEntries_whenLoaded_mapOrderAndRollbackStates() {
    List<NormalizedChangeset> changesets = List.of(
        new NormalizedChangeset(
            0,
            new ChangesetKey(Path.of("db/orders/ddl/changelog.yaml"), "demo", "001"),
            new Checksum("LIQUIBASE", "8:abc"),
            Set.of("dev"),
            Set.of("release"),
            true
        ),
        new NormalizedChangeset(
            1,
            new ChangesetKey(Path.of("db/orders/ddl/changelog.yaml"), "demo", "002"),
            new Checksum("LIQUIBASE", "8:def"),
            Set.of(),
            Set.of(),
            false
        )
    );

    List<ChangelogEntryView> entries = ChangelogEntryMapper.toEntries(changesets);

    assertEquals(2, entries.size());
    assertEquals(1, entries.get(0).order());
    assertEquals("defined", entries.get(0).rollback());
    assertEquals("dev", entries.get(0).contexts());
    assertEquals("release", entries.get(0).labels());
    assertEquals("001", entries.get(0).changesetId());
    assertEquals(2, entries.get(1).order());
    assertEquals("none defined", entries.get(1).rollback());
  }
}
