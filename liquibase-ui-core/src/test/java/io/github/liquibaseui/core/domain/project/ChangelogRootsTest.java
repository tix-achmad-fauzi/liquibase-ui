package io.github.liquibaseui.core.domain.project;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class ChangelogRootsTest {

  @Test
  void constructor_whenDmlRootMatchesDdlRoot_throwsValidationError() {
    assertThatThrownBy(() -> new ChangelogRoots(
        Path.of("db/changelog.yaml"),
        Path.of("db/changelog.yaml")
    )).isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("different from DDL");
  }
}
