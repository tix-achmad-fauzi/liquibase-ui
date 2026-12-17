package io.github.liquibaseui.core.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.liquibaseui.core.domain.project.ChangelogFormat;
import io.github.liquibaseui.core.domain.project.LogicalDatabase;
import io.github.liquibaseui.core.domain.project.Project;
import io.github.liquibaseui.core.domain.project.ProjectScaffold;
import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.error.ErrorCode;
import io.github.liquibaseui.core.port.ProjectRepository;
import io.github.liquibaseui.core.port.ProjectScaffolder;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;

class ProjectServiceTest {

  private static final Path WORKSPACE = Path.of("/workspace");
  private static final Path PROJECT_ROOT = WORKSPACE.resolve("demo");

  private final List<String> calls = new ArrayList<>();
  private final List<Project> saved = new ArrayList<>();

  @Test
  void scaffold_writesSkeletonThenSavesProjectWithDevEnvironmentAndRelativeRoots() {
    ProjectService service = service(root -> {}, project -> {});

    Project result = service.scaffold(WORKSPACE, scaffold(ChangelogFormat.XML));

    assertThat(calls).containsExactly("write:" + WORKSPACE + "|demo", "save");
    assertThat(saved).containsExactly(result);
    assertThat(result.name()).isEqualTo("demo");
    assertThat(result.rootPath()).isEqualTo(PROJECT_ROOT);
    assertThat(result.descriptorVersion()).isEqualTo(1);
    assertThat(result.connections()).isEmpty();
    assertThat(result.environments()).singleElement().satisfies(environment -> {
      assertThat(environment.name()).isEqualTo("dev");
      assertThat(environment.rank().value()).isEqualTo(1);
      assertThat(environment.protectedEnvironment()).isFalse();
    });
    assertThat(result.logicalDatabases()).singleElement().satisfies(database -> {
      assertThat(database.name()).isEqualTo("orders");
      assertThat(database.changelogs().ddlRoot()).isEqualTo(Path.of("ddl", "db.changelog-master.xml"));
      assertThat(database.changelogs().dmlRoot()).isEqualTo(Path.of("dml", "db.changelog-master.xml"));
    });
  }

  @Test
  void scaffold_withSqlFormat_usesYamlMasterRoots() {
    ProjectService service = service(root -> {}, project -> {});

    Project result = service.scaffold(WORKSPACE, scaffold(ChangelogFormat.SQL));

    LogicalDatabase database = result.logicalDatabases().getFirst();
    assertThat(database.changelogs().ddlRoot()).isEqualTo(Path.of("ddl", "db.changelog-master.yaml"));
    assertThat(database.changelogs().dmlRoot()).isEqualTo(Path.of("dml", "db.changelog-master.yaml"));
  }

  @Test
  void scaffold_whenSaveFails_discardsTheNewFolderAndRethrows() {
    IllegalStateException saveFailure = new IllegalStateException("disk full");
    ProjectService service = service(root -> {}, project -> {
      throw saveFailure;
    });

    assertThatThrownBy(() -> service.scaffold(WORKSPACE, scaffold(ChangelogFormat.YAML))).isSameAs(saveFailure);

    assertThat(calls).containsExactly("write:" + WORKSPACE + "|demo", "save", "discard:" + WORKSPACE + "|" + PROJECT_ROOT);
  }

  @Test
  void scaffold_whenSaveAndDiscardFail_rethrowsSaveFailureWithDiscardSuppressed() {
    IllegalStateException saveFailure = new IllegalStateException("disk full");
    IllegalStateException discardFailure = new IllegalStateException("cannot delete");
    ProjectService service = service(root -> {
      throw discardFailure;
    }, project -> {
      throw saveFailure;
    });

    assertThatThrownBy(() -> service.scaffold(WORKSPACE, scaffold(ChangelogFormat.YAML)))
        .isSameAs(saveFailure)
        .hasSuppressedException(discardFailure);
  }

  @Test
  void scaffold_whenTargetExists_doesNotSaveOrDiscard() {
    ProjectScaffolder refusing = new ProjectScaffolder() {
      @Override
      public Path writeSkeleton(Path workspaceRoot, ProjectScaffold scaffold) {
        calls.add("write");
        throw new CoreException(ErrorCode.PROJECT_ALREADY_EXISTS, "exists");
      }

      @Override
      public void discard(Path workspaceRoot, Path projectRoot) {
        calls.add("discard");
      }
    };
    ProjectService service = new ProjectService(new FakeRepository(project -> {}), new EnvironmentService(), refusing);

    assertThatThrownBy(() -> service.scaffold(WORKSPACE, scaffold(ChangelogFormat.YAML)))
        .isInstanceOf(CoreException.class)
        .extracting(exception -> ((CoreException) exception).getCode())
        .isEqualTo(ErrorCode.PROJECT_ALREADY_EXISTS);

    assertThat(calls).containsExactly("write");
    assertThat(saved).isEmpty();
  }

  @Test
  void scaffold_withoutConfiguredScaffolder_failsFast() {
    ProjectService service = new ProjectService(new FakeRepository(project -> {}));

    assertThatThrownBy(() -> service.scaffold(WORKSPACE, scaffold(ChangelogFormat.YAML)))
        .isInstanceOf(IllegalStateException.class);
    assertThat(saved).isEmpty();
  }

  @Test
  void scaffold_requiresArguments() {
    ProjectService service = service(root -> {}, project -> {});

    assertThatThrownBy(() -> service.scaffold(null, scaffold(ChangelogFormat.YAML)))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> service.scaffold(WORKSPACE, null)).isInstanceOf(NullPointerException.class);
  }

  private ProjectService service(Consumer<Path> onDiscard, Consumer<Project> onSave) {
    ProjectScaffolder scaffolder = new ProjectScaffolder() {
      @Override
      public Path writeSkeleton(Path workspaceRoot, ProjectScaffold scaffold) {
        calls.add("write:" + workspaceRoot + "|" + scaffold.directoryName());
        return workspaceRoot.resolve(scaffold.directoryName());
      }

      @Override
      public void discard(Path workspaceRoot, Path projectRoot) {
        calls.add("discard:" + workspaceRoot + "|" + projectRoot);
        onDiscard.accept(projectRoot);
      }
    };
    return new ProjectService(new FakeRepository(onSave), new EnvironmentService(), scaffolder);
  }

  private static ProjectScaffold scaffold(ChangelogFormat format) {
    return new ProjectScaffold("demo", "orders", "alice", format);
  }

  private final class FakeRepository implements ProjectRepository {

    private final Consumer<Project> onSave;

    private FakeRepository(Consumer<Project> onSave) {
      this.onSave = onSave;
    }

    @Override
    public Project save(Project project) {
      calls.add("save");
      onSave.accept(project);
      saved.add(project);
      return project;
    }

    @Override
    public Optional<Project> load(Path rootPath) {
      throw new UnsupportedOperationException();
    }

    @Override
    public Project initialize(Path rootPath, String projectName) {
      throw new UnsupportedOperationException();
    }

    @Override
    public List<Path> recentProjects() {
      throw new UnsupportedOperationException();
    }

    @Override
    public ImportResult importLiquibaseProperties(Path rootPath, Path propertiesPath) {
      throw new UnsupportedOperationException();
    }
  }
}
