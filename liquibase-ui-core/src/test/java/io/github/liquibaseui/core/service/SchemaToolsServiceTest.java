package io.github.liquibaseui.core.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.error.ErrorCode;
import io.github.liquibaseui.core.port.SchemaToolsPort;
import io.github.liquibaseui.core.port.SchemaToolsPort.GenerateChangelogPlan;
import io.github.liquibaseui.core.port.SchemaToolsPort.GenerateChangelogRequest;
import io.github.liquibaseui.core.port.SchemaToolsPort.SchemaDiffRequest;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SchemaToolsServiceTest {

  @TempDir
  Path workspace;

  private final List<GenerateChangelogRequest> generated = new ArrayList<>();
  private final List<SchemaDiffRequest> diffed = new ArrayList<>();
  private final SchemaToolsService service = new SchemaToolsService(new SchemaToolsPort() {
    @Override
    public SchemaDiffResult diff(SchemaDiffRequest request) {
      diffed.add(request);
      return new SchemaDiffResult(false, "No differences detected", List.of());
    }

    @Override
    public GenerateChangelogResult generateChangelog(GenerateChangelogRequest request) {
      generated.add(request);
      return new GenerateChangelogResult(request.outputPath(), "generated");
    }
  });
  private final ConnectionId source = ConnectionId.random();
  private Path project;
  private Path outside;

  @BeforeEach
  void projectInsideWorkspace() throws IOException {
    project = Files.createDirectories(workspace.resolve("orders-service"));
    outside = Files.createDirectories(workspace.resolve("elsewhere"));
  }

  @Test
  void plan_whenFileIsNew_returnsProjectRelativePathWithoutOverwrite() {
    GenerateChangelogPlan plan = service.planGenerateChangelog(request("db/generated/changelog.yaml"));

    assertThat(plan.outputPath()).isEqualTo(Path.of("db/generated/changelog.yaml"));
    assertThat(plan.overwritesExisting()).isFalse();
    assertThat(generated).isEmpty();
  }

  @Test
  void generate_passesTheRealAbsolutePathInsideTheRootToThePort() throws IOException {
    service.generateChangelog(request("db/changelog.xml"), false);

    assertThat(generated).singleElement().satisfies(request -> {
      assertThat(request.outputPath()).isEqualTo(project.toRealPath().resolve("db/changelog.xml"));
      assertThat(request.projectRoot()).isEqualTo(project.toRealPath());
      assertThat(request.sourceConnectionId()).isEqualTo(source);
    });
  }

  @Test
  void existingFile_isPlannedAsOverwrite_andGeneratedOnlyWhenConfirmed() throws IOException {
    Files.writeString(project.resolve("changelog.yaml"), "databaseChangeLog: []");

    assertThat(service.planGenerateChangelog(request("changelog.yaml")).overwritesExisting()).isTrue();
    assertCode(() -> service.generateChangelog(request("changelog.yaml"), false), ErrorCode.VALIDATION_FAILED);
    assertThat(generated).isEmpty();

    service.generateChangelog(request("changelog.yaml"), true);
    assertThat(generated).hasSize(1);
  }

  @Test
  void outputOutsideTheProjectRoot_isRejected() {
    assertCode(() -> service.planGenerateChangelog(request("../elsewhere/changelog.yaml")), ErrorCode.PATH_OUTSIDE_ROOT);
    assertCode(() -> service.planGenerateChangelog(request("db/../../changelog.yaml")), ErrorCode.PATH_OUTSIDE_ROOT);
    assertCode(() -> service.generateChangelog(request(outside.resolve("changelog.yaml").toString()), true),
        ErrorCode.PATH_OUTSIDE_ROOT);
    assertThat(generated).isEmpty();
  }

  @Test
  void symlinkThatLeavesTheRoot_isRejected_alsoWhenDangling() throws IOException {
    Files.createSymbolicLink(project.resolve("escape"), outside);
    Files.createSymbolicLink(project.resolve("dangling.yaml"), outside.resolve("not-yet.yaml"));

    assertCode(() -> service.generateChangelog(request("escape/changelog.yaml"), true), ErrorCode.PATH_OUTSIDE_ROOT);
    assertThatThrownBy(() -> service.generateChangelog(request("dangling.yaml"), true))
        .isInstanceOf(CoreException.class);
    assertThat(generated).isEmpty();
  }

  @Test
  void outputThatIsNotAChangelogFile_isRejected() throws IOException {
    Files.createDirectories(project.resolve("db.yaml"));

    assertCode(() -> service.planGenerateChangelog(request("changelog.txt")), ErrorCode.VALIDATION_FAILED);
    assertCode(() -> service.planGenerateChangelog(request("db")), ErrorCode.VALIDATION_FAILED);
    assertCode(() -> service.planGenerateChangelog(request("db.yaml")), ErrorCode.VALIDATION_FAILED);
    assertCode(() -> service.planGenerateChangelog(request(".")), ErrorCode.PATH_OUTSIDE_ROOT);
  }

  @Test
  void diff_ofAConnectionWithItself_isRejected() {
    ConnectionId target = ConnectionId.random();

    assertCode(() -> service.diff(new SchemaDiffRequest(source, source, null)), ErrorCode.VALIDATION_FAILED);
    service.diff(new SchemaDiffRequest(source, target, "  "));

    assertThat(diffed).singleElement().satisfies(request -> assertThat(request.defaultSchemaName()).isNull());
  }

  private GenerateChangelogRequest request(String outputPath) {
    return new GenerateChangelogRequest(source, project, Path.of(outputPath));
  }

  private static void assertCode(Runnable call, ErrorCode code) {
    assertThatThrownBy(call::run).isInstanceOfSatisfying(CoreException.class,
        exception -> assertThat(exception.getCode()).isEqualTo(code));
  }
}
