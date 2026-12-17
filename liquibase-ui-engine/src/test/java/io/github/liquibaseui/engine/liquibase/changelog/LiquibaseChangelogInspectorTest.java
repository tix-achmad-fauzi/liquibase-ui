package io.github.liquibaseui.engine.liquibase.changelog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.error.ErrorCode;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LiquibaseChangelogInspectorTest {

  private static final Path MASTER = Path.of("master.yaml");

  private final LiquibaseChangelogInspector inspector = new LiquibaseChangelogInspector();

  @TempDir
  Path projectRoot;

  @Test
  void inspect_keysAreProjectRootRelativeLikeTheTrackingTable() throws Exception {
    Files.createDirectories(projectRoot.resolve("db/tables"));
    Files.writeString(projectRoot.resolve("db/master.yaml"), """
        databaseChangeLog:
          - include:
              file: db/tables/customer.yaml
          - include:
              file: tables/orders.yaml
              relativeToChangelogFile: true
        """);
    String table = """
        databaseChangeLog:
          - changeSet:
              id: %s
              author: lbui
              changes:
                - createTable:
                    tableName: %s
                    columns:
                      - column: {name: id, type: INT}
        """;
    Files.writeString(projectRoot.resolve("db/tables/customer.yaml"), table.formatted("1", "customer"));
    Files.writeString(projectRoot.resolve("db/tables/orders.yaml"), table.formatted("2", "orders"));

    var result = inspector.inspect(ConnectionId.random(), projectRoot, Path.of("db/master.yaml"));

    assertThat(result).extracting(entry -> entry.key().path().toString().replace('\\', '/'))
        .containsExactly("db/tables/customer.yaml", "db/tables/orders.yaml");
  }

  @Test
  void inspectAndValidate_whenChangelogOutsideProject_failWithPathOutsideRoot() {
    assertThatThrownBy(() -> inspector.inspect(ConnectionId.random(), projectRoot, Path.of("../escape.yaml")))
        .isInstanceOf(CoreException.class)
        .satisfies(failure -> assertThat(((CoreException) failure).getCode()).isEqualTo(ErrorCode.PATH_OUTSIDE_ROOT));
    assertThatThrownBy(() -> inspector.validate(ConnectionId.random(), projectRoot, Path.of("missing.yaml")))
        .isInstanceOf(CoreException.class)
        .satisfies(failure -> assertThat(((CoreException) failure).getCode()).isEqualTo(ErrorCode.CHANGELOG_INVALID));
  }

  @Test
  void inspect_whenFormatsIncluded_returnsNormalizedExecutionOrder() {
    Path changelogRoot = resourcePath("changelog");

    var result = inspector.inspect(ConnectionId.random(), changelogRoot, MASTER);

    assertThat(result).hasSize(3);
    assertThat(result.stream().map(entry -> entry.key().id()).toList())
        .isEqualTo(List.of("first", "second", "third"));
  }

  @Test
  void inspect_whenRollbackMissing_marksRollbackAvailability() {
    Path changelogRoot = resourcePath("changelog");

    var result = inspector.inspect(ConnectionId.random(), changelogRoot, MASTER);

    assertThat(result.get(0).rollbackAvailable()).isFalse();
    assertThat(result.get(1).rollbackAvailable()).isTrue();
    assertThat(result.get(2).rollbackAvailable()).isTrue();
  }

  @Test
  void validate_whenRootExists_reportsValid() {
    Path changelogRoot = resourcePath("changelog");
    var validation = inspector.validate(ConnectionId.random(), changelogRoot, MASTER);

    assertThat(validation.valid()).isTrue();
  }

  @Test
  void findUnsafePromotionSemantics_whenNoRunAlwaysOrRunOnChange_returnsEmptyList() {
    Path changelogRoot = resourcePath("changelog");

    var unsafe = inspector.findUnsafePromotionSemantics(ConnectionId.random(), changelogRoot, MASTER);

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
