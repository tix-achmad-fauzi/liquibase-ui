package io.github.liquibaseui.core.domain.project;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.error.ErrorCode;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class ProjectScaffoldTest {

  private static ProjectScaffold scaffold(String name, String database, String author, ChangelogFormat format) {
    return new ProjectScaffold(name, database, author, format);
  }

  private static void assertCode(Runnable action, ErrorCode expected) {
    assertThatThrownBy(action::run)
        .isInstanceOf(CoreException.class)
        .satisfies(failure -> assertThat(((CoreException) failure).getCode()).isEqualTo(expected));
  }

  @ParameterizedTest
  @ValueSource(strings = {"demo", "Demo-1", "a", "0orders", "my.project_v2", "x-y.z"})
  void constructor_whenDirectoryNameValid_keepsName(String name) {
    assertThat(scaffold(name, "main", "alice", ChangelogFormat.YAML).directoryName()).isEqualTo(name);
  }

  @ParameterizedTest
  @ValueSource(strings = {"", " ", "..", ".", "a/b", "a\\b", ".x", "-x", "_x", "C:", "a b", " demo", "demo ",
      "démo", "a\nb", "a∕b"})
  void constructor_whenDirectoryNameInvalid_throwsProjectNameInvalid(String name) {
    assertCode(() -> scaffold(name, "main", "alice", ChangelogFormat.YAML), ErrorCode.PROJECT_NAME_INVALID);
  }

  @Test
  void constructor_whenDirectoryNameIs64Characters_accepts() {
    String name = "a".repeat(64);

    assertThat(scaffold(name, "main", "alice", ChangelogFormat.YAML).directoryName()).isEqualTo(name);
  }

  @Test
  void constructor_whenDirectoryNameIs65Characters_throwsProjectNameInvalid() {
    assertCode(() -> scaffold("a".repeat(65), "main", "alice", ChangelogFormat.YAML),
        ErrorCode.PROJECT_NAME_INVALID);
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "   ", "\t"})
  void constructor_whenLogicalDatabaseBlank_throwsValidationFailed(String database) {
    assertCode(() -> scaffold("demo", database, "alice", ChangelogFormat.YAML), ErrorCode.VALIDATION_FAILED);
  }

  @Test
  void constructor_whenLogicalDatabaseOver100CodePoints_throwsValidationFailed() {
    assertCode(() -> scaffold("demo", "d".repeat(101), "alice", ChangelogFormat.YAML), ErrorCode.VALIDATION_FAILED);
  }

  @Test
  void constructor_whenLogicalDatabaseHas100CodePoints_acceptsAndTrims() {
    ProjectScaffold result = scaffold("demo", "  " + "d".repeat(100) + "  ", "alice", ChangelogFormat.YAML);

    assertThat(result.logicalDatabase()).isEqualTo("d".repeat(100));
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "   ", "a:b", ":", "a\nb", "a\rb", "a b", "a\u0085b"})
  void constructor_whenAuthorInvalid_throwsValidationFailed(String author) {
    assertCode(() -> scaffold("demo", "main", author, ChangelogFormat.YAML), ErrorCode.VALIDATION_FAILED);
  }

  @Test
  void constructor_whenAuthorOver64Characters_throwsValidationFailed() {
    assertCode(() -> scaffold("demo", "main", "a".repeat(65), ChangelogFormat.YAML), ErrorCode.VALIDATION_FAILED);
  }

  @Test
  void constructor_whenAuthorHas64Characters_acceptsAndTrims() {
    assertThat(scaffold("demo", "main", " " + "a".repeat(64) + " ", ChangelogFormat.YAML).author())
        .isEqualTo("a".repeat(64));
  }

  @ParameterizedTest
  @ValueSource(strings = {"O'Brien", "a<b>&\"c\"", "Jane Doe", "jane.doe@example.com"})
  void constructor_whenAuthorHasMarkupCharacters_keepsAuthor(String author) {
    assertThat(scaffold("demo", "main", author, ChangelogFormat.XML).author()).isEqualTo(author);
  }

  @Test
  void constructor_whenFormatNull_isRefused() {
    assertThatThrownBy(() -> scaffold("demo", "main", "alice", null))
        .isInstanceOf(NullPointerException.class)
        .hasMessageContaining("format");
  }

  @ParameterizedTest
  @NullSource
  void constructor_whenTextFieldNull_isRefused(String value) {
    assertThatThrownBy(() -> scaffold(value, "main", "alice", ChangelogFormat.YAML))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> scaffold("demo", value, "alice", ChangelogFormat.YAML))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> scaffold("demo", "main", value, ChangelogFormat.YAML))
        .isInstanceOf(NullPointerException.class);
  }

  @Test
  void files_whenYaml_listsDescriptorAndYamlMastersAndExamples() {
    assertThat(scaffold("demo", "main", "alice", ChangelogFormat.YAML).files()).containsExactly(
        Path.of("liquibase-ui.yaml"),
        Path.of("ddl/db.changelog-master.yaml"),
        Path.of("ddl/changesets/0001-example.yaml"),
        Path.of("dml/db.changelog-master.yaml"),
        Path.of("dml/changesets/0001-example.yaml"));
  }

  @Test
  void files_whenXml_listsXmlMastersAndExamples() {
    assertThat(scaffold("demo", "main", "alice", ChangelogFormat.XML).files()).containsExactly(
        Path.of("liquibase-ui.yaml"),
        Path.of("ddl/db.changelog-master.xml"),
        Path.of("ddl/changesets/0001-example.xml"),
        Path.of("dml/db.changelog-master.xml"),
        Path.of("dml/changesets/0001-example.xml"));
  }

  @Test
  void files_whenSql_hasYamlMastersAndSqlExamples() {
    ProjectScaffold result = scaffold("demo", "main", "alice", ChangelogFormat.SQL);

    assertThat(result.files()).containsExactly(
        Path.of("liquibase-ui.yaml"),
        Path.of("ddl/db.changelog-master.yaml"),
        Path.of("ddl/changesets/0001-example.sql"),
        Path.of("dml/db.changelog-master.yaml"),
        Path.of("dml/changesets/0001-example.sql"));
  }

  @ParameterizedTest
  @EnumSource(ChangelogFormat.class)
  void layout_forEveryFormat_hasSeparateDdlAndDmlRootsInsideTheProject(ChangelogFormat format) {
    ProjectScaffold result = scaffold("demo", "main", "alice", format);

    assertThat(result.ddlMaster()).isNotEqualTo(result.dmlMaster());
    assertThat(result.ddlMaster().getParent()).isEqualTo(Path.of("ddl"));
    assertThat(result.dmlMaster().getParent()).isEqualTo(Path.of("dml"));
    assertThat(result.ddlExample()).isEqualTo(Path.of("ddl/changesets/0001-example." + format.exampleExtension()));
    assertThat(result.dmlExample()).isEqualTo(Path.of("dml/changesets/0001-example." + format.exampleExtension()));
    assertThat(result.files()).hasSize(5).allSatisfy(file -> assertThat(file.isAbsolute()).isFalse());
    assertThat(new ChangelogRoots(result.ddlMaster(), result.dmlMaster()).ddlRoot()).isEqualTo(result.ddlMaster());
  }

  @Test
  void exampleChangesetId_forEachStream_isPrefixedWithTheStream() {
    assertThat(ProjectScaffold.exampleChangesetId("ddl")).isEqualTo("ddl-0001-example");
    assertThat(ProjectScaffold.exampleChangesetId("dml")).isEqualTo("dml-0001-example");
  }

  @Test
  void changelogFormat_extensions_matchTheAssumption() {
    assertThat(List.of(ChangelogFormat.values()))
        .extracting(ChangelogFormat::masterExtension, ChangelogFormat::exampleExtension)
        .containsExactly(
            org.assertj.core.groups.Tuple.tuple("yaml", "yaml"),
            org.assertj.core.groups.Tuple.tuple("xml", "xml"),
            org.assertj.core.groups.Tuple.tuple("yaml", "sql"));
  }
}
