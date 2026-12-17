package io.github.liquibaseui.store.project;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import io.github.liquibaseui.core.domain.project.ChangelogFormat;
import io.github.liquibaseui.core.domain.project.ProjectScaffold;
import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.error.ErrorCode;
import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;
import javax.xml.parsers.DocumentBuilderFactory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.xml.sax.InputSource;

class ProjectSkeletonWriterTest {

  private static final ObjectMapper YAML = new ObjectMapper(new YAMLFactory());

  @TempDir
  Path workspace;

  private final ProjectSkeletonWriter writer = new ProjectSkeletonWriter();

  @ParameterizedTest
  @EnumSource(ChangelogFormat.class)
  void writeSkeleton_createsExpectedTreeWithEmptyMastersAndExamples(ChangelogFormat format) throws IOException {
    ProjectScaffold scaffold = new ProjectScaffold("demo", "orders", "alice", format);

    Path root = writer.writeSkeleton(workspace, scaffold);

    assertThat(root).isEqualTo(workspace.resolve("demo").toRealPath());
    assertThat(files(root)).containsExactlyInAnyOrder(
        scaffold.ddlMaster(), scaffold.ddlExample(), scaffold.dmlMaster(), scaffold.dmlExample());
    assertThat(workspace).isDirectoryNotContaining(path -> path.getFileName().toString().startsWith("."));

    for (String stream : List.of("ddl", "dml")) {
      Path master = root.resolve(stream.equals("ddl") ? scaffold.ddlMaster() : scaffold.dmlMaster());
      Path example = root.resolve(stream.equals("ddl") ? scaffold.ddlExample() : scaffold.dmlExample());
      String masterText = Files.readString(master);
      String exampleText = Files.readString(example);

      assertThat(exampleText).contains(stream + "-0001-example").contains("alice").doesNotContain("${");
      assertThat(masterText).contains("0001-example." + format.exampleExtension()).doesNotContain("${");
      assertThat(masterText).doesNotContain("changeSet").doesNotContain("--changeset");
      assertMasterHasNoChangesetsAndIncludeOnlyInComment(format, masterText);
    }
  }

  @Test
  void writeSkeleton_sqlFormat_hasYamlMastersAndFormattedSqlExamples() throws IOException {
    Path root = writer.writeSkeleton(workspace, new ProjectScaffold("demo", "orders", "alice", ChangelogFormat.SQL));

    assertThat(root.resolve("ddl/db.changelog-master.yaml")).exists();
    String example = Files.readString(root.resolve("dml/changesets/0001-example.sql"));
    assertThat(example).startsWith("--liquibase formatted sql")
        .contains("--changeset alice:dml-0001-example")
        .contains("--comment:")
        .contains("-- TODO: replace this comment with your SQL statements.");
  }

  @Test
  void writeSkeleton_xmlAuthorWithSpecialCharacters_rendersValidXml() throws Exception {
    String author = "a<b>&\"c'd";
    Path root = writer.writeSkeleton(workspace, new ProjectScaffold("demo", "orders", author, ChangelogFormat.XML));

    for (Path file : List.of(root.resolve("ddl/changesets/0001-example.xml"), root.resolve("dml/db.changelog-master.xml"))) {
      var document = DocumentBuilderFactory.newDefaultNSInstance().newDocumentBuilder()
          .parse(new InputSource(new StringReader(Files.readString(file))));
      assertThat(document.getDocumentElement().getLocalName()).isEqualTo("databaseChangeLog");
    }
    var changeSet = DocumentBuilderFactory.newDefaultNSInstance().newDocumentBuilder()
        .parse(root.resolve("ddl/changesets/0001-example.xml").toFile())
        .getElementsByTagNameNS("*", "changeSet").item(0);
    assertThat(changeSet.getAttributes().getNamedItem("author").getNodeValue()).isEqualTo(author);
    assertThat(changeSet.getAttributes().getNamedItem("id").getNodeValue()).isEqualTo("ddl-0001-example");
  }

  @Test
  void writeSkeleton_xmlAuthorWithControlCharacter_isRefusedAndLeavesNothing() throws IOException {
    ProjectScaffold scaffold = new ProjectScaffold("demo", "orders", "a\u0001b", ChangelogFormat.XML);

    assertThatThrownBy(() -> writer.writeSkeleton(workspace, scaffold))
        .isInstanceOfSatisfying(CoreException.class, e -> assertThat(e.getCode()).isEqualTo(ErrorCode.VALIDATION_FAILED));
    assertThat(listWorkspace()).isEmpty();
  }

  @Test
  void writeSkeleton_yamlAuthorWithSpecialCharacters_rendersValidYaml() throws IOException {
    String author = "a\"b\\c'd #e [f]\t{g} - h";
    Path root = writer.writeSkeleton(workspace, new ProjectScaffold("demo", "orders", author, ChangelogFormat.YAML));

    JsonNode example = YAML.readTree(root.resolve("dml/changesets/0001-example.yaml").toFile());
    JsonNode changeSet = example.get("databaseChangeLog").get(0).get("changeSet");
    assertThat(changeSet.get("author").asText()).isEqualTo(author);
    assertThat(changeSet.get("id").asText()).isEqualTo("dml-0001-example");
    assertThat(changeSet.get("changes")).isEmpty();
  }

  @Test
  void writeSkeleton_authorLookingLikePlaceholder_isNotExpandedTwice() throws IOException {
    Path root = writer.writeSkeleton(workspace,
        new ProjectScaffold("demo", "orders", "${changesetId}", ChangelogFormat.SQL));

    assertThat(Files.readString(root.resolve("ddl/changesets/0001-example.sql")))
        .contains("--changeset ${changesetId}:ddl-0001-example");
  }

  @Test
  void writeSkeleton_whenTargetExists_refusesAndLeavesItUnchanged() throws IOException {
    Path existing = Files.createDirectory(workspace.resolve("demo"));
    Path marker = Files.writeString(existing.resolve("marker.txt"), "keep");

    assertThatThrownBy(() -> writer.writeSkeleton(workspace,
        new ProjectScaffold("demo", "orders", "alice", ChangelogFormat.YAML)))
        .isInstanceOfSatisfying(CoreException.class,
            e -> assertThat(e.getCode()).isEqualTo(ErrorCode.PROJECT_ALREADY_EXISTS));

    assertThat(Files.readString(marker)).isEqualTo("keep");
    assertThat(files(existing)).containsExactly(Path.of("marker.txt"));
    assertThat(listWorkspace()).containsExactly("demo");
  }

  @Test
  void writeSkeleton_whenTargetExistsOnlyDifferingByCase_followsFilesystemSemantics() throws IOException {
    Files.createDirectory(workspace.resolve("Demo"));
    boolean caseInsensitive = Files.exists(workspace.resolve("demo"));

    if (caseInsensitive) {
      assertThatThrownBy(() -> writer.writeSkeleton(workspace,
          new ProjectScaffold("demo", "orders", "alice", ChangelogFormat.YAML)))
          .isInstanceOfSatisfying(CoreException.class,
              e -> assertThat(e.getCode()).isEqualTo(ErrorCode.PROJECT_ALREADY_EXISTS));
    } else {
      assertThat(writer.writeSkeleton(workspace, new ProjectScaffold("demo", "orders", "alice", ChangelogFormat.YAML)))
          .exists();
    }
  }

  @Test
  void writeSkeleton_whenWriteFailsMidway_leavesNoProjectAndNoTempFolder() throws IOException {
    AtomicInteger loads = new AtomicInteger();
    ProjectSkeletonWriter failing = new ProjectSkeletonWriter(resource -> {
      if (loads.incrementAndGet() == 3) {
        throw new IllegalStateException("boom");
      }
      return "x";
    });

    assertThatThrownBy(() -> failing.writeSkeleton(workspace,
        new ProjectScaffold("demo", "orders", "alice", ChangelogFormat.YAML)))
        .isInstanceOf(IllegalStateException.class);

    assertThat(loads.get()).isEqualTo(3);
    assertThat(listWorkspace()).isEmpty();
  }

  @Test
  void writeSkeleton_whenWorkspaceRootIsMissing_isRefused() {
    assertThatThrownBy(() -> writer.writeSkeleton(workspace.resolve("missing"),
        new ProjectScaffold("demo", "orders", "alice", ChangelogFormat.YAML)))
        .isInstanceOfSatisfying(CoreException.class,
            e -> assertThat(e.getCode()).isEqualTo(ErrorCode.VALIDATION_FAILED));
  }

  @Test
  void discard_removesAProjectThisWriterCreated() throws IOException {
    Path root = writer.writeSkeleton(workspace, new ProjectScaffold("demo", "orders", "alice", ChangelogFormat.YAML));
    Files.writeString(root.resolve("liquibase-ui.yaml"), "descriptor");

    writer.discard(workspace, root);

    assertThat(listWorkspace()).isEmpty();
  }

  @Test
  void discard_refusesFoldersItDidNotCreate() throws IOException {
    Path foreign = Files.createDirectory(workspace.resolve("foreign"));

    assertThatThrownBy(() -> writer.discard(workspace, foreign))
        .isInstanceOfSatisfying(CoreException.class,
            e -> assertThat(e.getCode()).isEqualTo(ErrorCode.VALIDATION_FAILED));
    assertThat(foreign).exists();
  }

  @Test
  void discard_refusesPathsOutsideTheWorkspace(@TempDir Path elsewhere) {
    assertThatThrownBy(() -> writer.discard(workspace, elsewhere))
        .isInstanceOfSatisfying(CoreException.class,
            e -> assertThat(e.getCode()).isEqualTo(ErrorCode.PATH_OUTSIDE_ROOT));
    assertThat(elsewhere).exists();
  }

  @Test
  void discard_refusesTheWorkspaceRootItself() {
    assertThatThrownBy(() -> writer.discard(workspace, workspace))
        .isInstanceOfSatisfying(CoreException.class,
            e -> assertThat(e.getCode()).isEqualTo(ErrorCode.PATH_OUTSIDE_ROOT));
    assertThat(workspace).exists();
  }

  private void assertMasterHasNoChangesetsAndIncludeOnlyInComment(ChangelogFormat format, String master) throws IOException {
    if (format == ChangelogFormat.XML) {
      var document = parseXml(master);
      assertThat(document.getElementsByTagNameNS("*", "changeSet").getLength()).isZero();
      assertThat(document.getElementsByTagNameNS("*", "include").getLength()).isZero();
    } else {
      JsonNode root = YAML.readTree(master);
      assertThat(root.get("databaseChangeLog")).isEmpty();
      assertThat(master.lines().filter(line -> line.contains("include")).allMatch(line -> line.startsWith("#"))).isTrue();
    }
  }

  private static org.w3c.dom.Document parseXml(String text) throws IOException {
    try {
      return DocumentBuilderFactory.newDefaultNSInstance().newDocumentBuilder()
          .parse(new InputSource(new StringReader(text)));
    } catch (Exception exception) {
      throw new IOException(exception);
    }
  }

  private List<String> listWorkspace() throws IOException {
    try (Stream<Path> entries = Files.list(workspace)) {
      return entries.map(path -> path.getFileName().toString()).sorted().toList();
    }
  }

  private static List<Path> files(Path root) throws IOException {
    try (Stream<Path> walk = Files.walk(root)) {
      return walk.filter(Files::isRegularFile).map(root::relativize).toList();
    }
  }
}
