package io.github.liquibaseui.engine.liquibase.changelog;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.liquibaseui.core.domain.project.ConnectionId;
import java.net.URL;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

class LiquibaseChangelogInspectorTest {

  private final LiquibaseChangelogInspector inspector = new LiquibaseChangelogInspector();

  @Test
  void inspect_whenFormatsIncluded_returnsNormalizedExecutionOrder() {
    Path changelogRoot = resourcePath("changelog/master.yaml");

    var result = inspector.inspect(ConnectionId.random(), changelogRoot);

    assertThat(result).hasSize(3);
    assertThat(result.stream().map(entry -> entry.key().id()).toList())
        .isEqualTo(List.of("first", "second", "third"));
  }

  @Test
  void inspect_whenRollbackMissing_marksRollbackAvailability() {
    Path changelogRoot = resourcePath("changelog/master.yaml");

    var result = inspector.inspect(ConnectionId.random(), changelogRoot);

    assertThat(result.get(0).rollbackAvailable()).isFalse();
    assertThat(result.get(1).rollbackAvailable()).isTrue();
    assertThat(result.get(2).rollbackAvailable()).isTrue();
  }

  @Test
  void validate_whenRootExists_reportsValid() {
    Path changelogRoot = resourcePath("changelog/master.yaml");
    var validation = inspector.validate(ConnectionId.random(), changelogRoot);

    assertThat(validation.valid()).isTrue();
  }

  @Test
  void findUnsafePromotionSemantics_whenNoRunAlwaysOrRunOnChange_returnsEmptyList() {
    Path changelogRoot = resourcePath("changelog/master.yaml");

    var unsafe = inspector.findUnsafePromotionSemantics(ConnectionId.random(), changelogRoot);

    assertThat(unsafe).isEmpty();
  }

  private static Path resourcePath(String resource) {
    URL url = LiquibaseChangelogInspectorTest.class.getClassLoader().getResource(resource);
    if (url == null) {
      throw new IllegalStateException("Missing test resource: " + resource);
    }
    try {
      return Path.of(url.toURI());
    } catch (Exception exception) {
      throw new IllegalStateException("Invalid test resource URL: " + resource, exception);
    }
  }
}
