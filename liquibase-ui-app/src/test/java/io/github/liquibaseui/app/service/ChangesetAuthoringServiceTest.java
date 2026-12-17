package io.github.liquibaseui.app.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.liquibaseui.app.service.ChangesetAuthoringService.AuthoringFormat;
import io.github.liquibaseui.app.service.ChangesetAuthoringService.GeneratedChangeset;
import io.github.liquibaseui.app.service.ChangesetAuthoringService.OutputStatus;
import io.github.liquibaseui.app.service.ChangesetAuthoringService.StreamAuthoringRequest;
import io.github.liquibaseui.core.domain.changelog.NormalizedChangeset;
import io.github.liquibaseui.core.domain.project.ChangelogRoots;
import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.core.domain.project.LogicalDatabase;
import io.github.liquibaseui.core.domain.project.LogicalDatabaseId;
import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.error.ErrorCode;
import io.github.liquibaseui.engine.liquibase.changelog.LiquibaseChangelogInspector;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.UnaryOperator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

class ChangesetAuthoringServiceTest {

  @TempDir
  Path tempDir;

  /** 2026-12-16T07:30Z is 14:xx in Asia/Jakarta. */
  private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-16T07:30:00Z"), ZoneOffset.UTC);

  private final ChangesetAuthoringService service =
      new ChangesetAuthoringService(CLOCK, new MasterChangelogLocks(), new ChangesetIdGenerator(ZoneId.of("Asia/Jakarta")));

  @ParameterizedTest
  @EnumSource(AuthoringFormat.class)
  void generateAndValidate_whenValuesHaveMarkupCharacters_keepsThemLiteral(AuthoringFormat format) throws Exception {
    scaffold();
    Path file = service.generateAndValidate(new StreamAuthoringRequest(tempDir, database(DDL_MASTER, DML_MASTER),
        ChangelogStream.DDL, "Add orders", "new", format, "o'neil \"x\" \\ <a@b>", "fix: a # b {c}",
        "SELECT ']]>'\r\n\n  , 1;\nSELECT 2;", "SELECT ']]>';")).file();

    NormalizedChangeset changeset = new LiquibaseChangelogInspector()
        .inspect(ConnectionId.random(), file.getParent(), file.getFileName()).getFirst();
    assertEquals("o'neil \"x\" \\ <a@b>", changeset.key().author());
  }

  // --- v11 Task 3: stream-based authoring (docs/v11/PLAN.md) ---

  private static final String DDL_MASTER = "ddl/db.changelog-master.yaml";
  private static final String DML_MASTER = "dml/db.changelog-master.yaml";

  @Test
  void changesetsFolder_whenStreamChosen_isChangesetsNextToThatMaster() throws Exception {
    Path root = tempDir.toRealPath();
    LogicalDatabase database = database(DDL_MASTER, DML_MASTER);

    assertEquals(root.resolve("ddl/changesets"), service.changesetsFolder(tempDir, database, ChangelogStream.DDL));
    assertEquals(root.resolve("dml/changesets"), service.changesetsFolder(tempDir, database, ChangelogStream.DML));
    assertEquals(root.resolve("app/sql/changesets"),
        service.changesetsFolder(tempDir, database("app/sql/main.xml", null), ChangelogStream.DDL));
    assertEquals(root.resolve("changesets"),
        service.changesetsFolder(tempDir, database("master.yaml", null), ChangelogStream.DDL));
  }

  @ParameterizedTest
  @EnumSource(ChangelogStream.class)
  void generateAndValidate_whenStreamChosen_writesIntoThatStreamsChangesetsFolder(ChangelogStream stream)
      throws Exception {
    scaffold();
    Path file = service.generateAndValidate(streamRequest(stream, "orders", AuthoringFormat.XML, null)).file();

    String folder = stream == ChangelogStream.DDL ? "ddl" : "dml";
    assertEquals(tempDir.toRealPath().resolve(folder + "/changesets/orders.xml"), file);
    assertTrue(Files.readString(file).contains("<changeSet id=\"2026121614-0001-add-orders\""));
  }

  @Test
  void generateAndValidate_whenChangesetsFolderIsMissing_createsIt() throws Exception {
    scaffold();
    assertFalse(Files.exists(tempDir.resolve("ddl/changesets")));

    service.generateAndValidate(streamRequest(ChangelogStream.DDL, "a", AuthoringFormat.YAML, null));

    assertTrue(Files.isRegularFile(tempDir.resolve("ddl/changesets/a.yaml")));
  }

  @Test
  void checkOutput_whenLogicalDatabaseHasNoDmlRoot_throwsStreamUnavailable() throws Exception {
    LogicalDatabase ddlOnly = database(DDL_MASTER, null);
    StreamAuthoringRequest request = new StreamAuthoringRequest(tempDir, ddlOnly, ChangelogStream.DML, "Add orders",
        "a", AuthoringFormat.XML, "tester", "comment", "SELECT 1", null);

    assertFalse(ChangelogStream.DML.isAvailable(ddlOnly));
    assertTrue(ChangelogStream.DDL.isAvailable(ddlOnly));
    assertEquals(ErrorCode.CHANGELOG_STREAM_UNAVAILABLE, assertThrows(CoreException.class,
        () -> service.checkOutput(tempDir, ddlOnly, ChangelogStream.DML, "a", AuthoringFormat.XML)).getCode());
    assertEquals(ErrorCode.CHANGELOG_STREAM_UNAVAILABLE, assertThrows(CoreException.class,
        () -> service.generateAndValidate(request)).getCode());
    assertTrue(isEmpty(tempDir));
  }

  @ParameterizedTest
  @ValueSource(strings = {"", " ", "a/b", "a\\b", "..", "../x", ".x", ".xml", "a b", "-a", "a:b"})
  void checkOutput_whenFileNameIsNotABareName_isInvalidAndNothingIsWritten(String name) throws Exception {
    LogicalDatabase database = database(DDL_MASTER, DML_MASTER);
    scaffold();

    assertEquals(OutputStatus.INVALID_NAME,
        service.checkOutput(tempDir, database, ChangelogStream.DDL, name, AuthoringFormat.XML));
    assertFails(ErrorCode.VALIDATION_FAILED, streamRequest(ChangelogStream.DDL, name, AuthoringFormat.XML, null));
    assertFalse(Files.exists(tempDir.resolve("ddl/changesets")));
    assertEquals(EMPTY_MASTER, Files.readString(tempDir.resolve(DDL_MASTER)));
  }

  @Test
  void checkOutput_whenFileNameIsTooLong_isInvalid() {
    LogicalDatabase database = database(DDL_MASTER, DML_MASTER);

    assertEquals(OutputStatus.AVAILABLE,
        service.checkOutput(tempDir, database, ChangelogStream.DDL, "a".repeat(150), AuthoringFormat.XML));
    assertEquals(OutputStatus.INVALID_NAME,
        service.checkOutput(tempDir, database, ChangelogStream.DDL, "a".repeat(151), AuthoringFormat.XML));
  }

  @ParameterizedTest
  @CsvSource({
      "orders,XML,orders.xml",
      "orders.xml,XML,orders.xml",
      "orders.XML,XML,orders.XML",
      "orders,YAML,orders.yaml",
      "orders.yaml,YAML,orders.yaml",
      "orders.yml,YAML,orders.yml",
      "orders.xml,YAML,orders.xml.yaml",
      "orders.yaml,XML,orders.yaml.xml",
      "' orders ',XML,orders.xml",
      "2026121614-0001-add-orders,YAML,2026121614-0001-add-orders.yaml"
  })
  void fileNameFor_whenNameIsValid_appendsTheExtensionOnlyWhenMissing(String typed, AuthoringFormat format,
      String expected) {
    assertEquals(expected, ChangesetAuthoringService.fileNameFor(typed, format).orElseThrow());
  }

  @Test
  void generateAndValidate_whenFileNameIsOmitted_namesTheFileAfterTheId() throws Exception {
    scaffold();

    Path file = service.generateAndValidate(
        streamRequest(ChangelogStream.DDL, null, AuthoringFormat.YAML, null)).file();

    assertEquals("2026121614-0001-add-orders.yaml", file.getFileName().toString());
  }

  @Test
  void generateAndValidate_whenStreamFileExists_neverReplacesIt() throws Exception {
    scaffold();
    Path existing = tempDir.resolve("ddl/changesets/a.xml");
    Files.createDirectories(existing.getParent());
    Files.writeString(existing, "keep me");
    LogicalDatabase database = database(DDL_MASTER, DML_MASTER);

    assertEquals(OutputStatus.EXISTS,
        service.checkOutput(tempDir, database, ChangelogStream.DDL, "a", AuthoringFormat.XML));
    assertEquals(OutputStatus.AVAILABLE,
        service.checkOutput(tempDir, database, ChangelogStream.DML, "a", AuthoringFormat.XML));
    assertFails(ErrorCode.VALIDATION_FAILED, streamRequest(ChangelogStream.DDL, "a", AuthoringFormat.XML, null));
    assertEquals("keep me", Files.readString(existing));
  }

  @Test
  void generateAndValidate_whenMasterLeavesTheProject_writesNothing() throws Exception {
    Path project = Files.createDirectory(tempDir.resolve("project"));
    Path outside = Files.createDirectory(tempDir.resolve("outside"));
    LogicalDatabase escaping = database("../outside/master.yaml", null);
    StreamAuthoringRequest request = new StreamAuthoringRequest(project, escaping, ChangelogStream.DDL, "Add orders",
        "a", AuthoringFormat.XML, "tester", "comment", "SELECT 1", null);

    assertEquals(OutputStatus.OUTSIDE_PROJECT,
        service.checkOutput(project, escaping, ChangelogStream.DDL, "a", AuthoringFormat.XML));
    assertEquals(ErrorCode.PATH_OUTSIDE_ROOT,
        assertThrows(CoreException.class, () -> service.generateAndValidate(request)).getCode());
    assertTrue(isEmpty(outside));
  }

  @Test
  void generateAndValidate_whenChangesetsFolderIsASymlinkOutside_writesNothing() throws Exception {
    Path project = Files.createDirectories(tempDir.resolve("project/ddl"));
    Path outside = Files.createDirectory(tempDir.resolve("outside"));
    Files.createSymbolicLink(project.resolve("changesets"), outside);
    Files.writeString(project.resolve("db.changelog-master.yaml"), EMPTY_MASTER);
    LogicalDatabase database = database(DDL_MASTER, null);
    StreamAuthoringRequest request = new StreamAuthoringRequest(tempDir.resolve("project"), database,
        ChangelogStream.DDL, "Add orders", "a", AuthoringFormat.XML, "tester", "comment", "SELECT 1", null);

    assertEquals(OutputStatus.OUTSIDE_PROJECT,
        service.checkOutput(tempDir.resolve("project"), database, ChangelogStream.DDL, "a", AuthoringFormat.XML));
    assertEquals(ErrorCode.PATH_OUTSIDE_ROOT,
        assertThrows(CoreException.class, () -> service.generateAndValidate(request)).getCode());
    assertTrue(isEmpty(outside));
  }

  @ParameterizedTest
  @EnumSource(AuthoringFormat.class)
  void generateAndValidate_whenRollbackGiven_writesARollbackLiquibaseParses(AuthoringFormat format) throws Exception {
    scaffold();
    Path file = service.generateAndValidate(streamRequest(ChangelogStream.DDL, "a", format,
        "DROP TABLE orders;\n-- undo ']]>'")).file();

    assertTrue(rollbackAvailable(file));
    String content = Files.readString(file);
    if (format == AuthoringFormat.XML) {
      assertTrue(content.contains("<rollback><![CDATA[DROP TABLE orders;\n-- undo ']]]]><![CDATA[>'"
          + "]]></rollback>"));
    } else {
      assertTrue(content.contains("      rollback:\n        - sql:\n            sql: |\n"
          + "              DROP TABLE orders;\n              -- undo ']]>'\n"));
    }
  }

  @ParameterizedTest
  @EnumSource(AuthoringFormat.class)
  void generateAndValidate_whenRollbackIsNullOrBlank_writesNoRollbackBlock(AuthoringFormat format) throws Exception {
    scaffold();
    for (String rollback : new String[] {null, "", "  \n "}) {
      Path file = service.generateAndValidate(streamRequest(ChangelogStream.DDL,
          "r" + (rollback == null ? "null" : rollback.length()), format, rollback)).file();

      assertFalse(rollbackAvailable(file));
      assertFalse(Files.readString(file).contains("rollback"));
    }
  }

  @Test
  void streamAuthoringRequest_whenValuesAreLoose_normalizesThem() {
    StreamAuthoringRequest request = new StreamAuthoringRequest(tempDir, database(DDL_MASTER, null),
        ChangelogStream.DDL, " Add orders ", " a ", AuthoringFormat.XML, " tester ", " c ", " SELECT 1 ", "  \n");

    assertEquals("Add orders", request.title());
    assertEquals("a", request.fileName());
    assertEquals("SELECT 1", request.sql());
    assertEquals(null, request.rollbackSql());
    assertThrows(IllegalArgumentException.class, () -> new StreamAuthoringRequest(tempDir, database(DDL_MASTER, null),
        ChangelogStream.DDL, " ", null, AuthoringFormat.XML, "tester", "c", "SELECT 1", null));
  }

  // --- v11 Task 4: id preview ---

  @Test
  void previewId_whenStreamIsEmpty_startsAtOne() {
    assertEquals("2026121614-0001-add-orders-table",
        service.previewId(tempDir, database(DDL_MASTER, DML_MASTER), ChangelogStream.DDL, "Add Orders Table!"));
  }

  @Test
  void previewId_whenIdsAndFileNamesExist_usesTheHighestSequencePlusOne() throws Exception {
    writeMaster("ddl", "2026121510-0007-x");
    Path changesets = Files.createDirectories(tempDir.resolve("ddl/changesets"));
    Files.writeString(changesets.resolve("2026121609-0009-y.yaml"), "not listed in the master");
    Files.writeString(changesets.resolve("0001-example.yaml"), "ignored");

    assertEquals("2026121614-0010-next",
        service.previewId(tempDir, database(DDL_MASTER, DML_MASTER), ChangelogStream.DDL, "next"));
  }

  @Test
  void previewId_whenStreamsDiffer_countsEachStreamOnItsOwn() throws Exception {
    writeMaster("ddl", "2026121510-0007-x");

    LogicalDatabase database = database(DDL_MASTER, DML_MASTER);
    assertEquals("2026121614-0008-a", service.previewId(tempDir, database, ChangelogStream.DDL, "a"));
    assertEquals("2026121614-0001-a", service.previewId(tempDir, database, ChangelogStream.DML, "a"));
  }

  @Test
  void previewId_whenIdsDoNotFollowThePattern_ignoresThem() throws Exception {
    writeMaster("ddl", "v5-xml-1");

    assertEquals("2026121614-0001-a",
        service.previewId(tempDir, database(DDL_MASTER, DML_MASTER), ChangelogStream.DDL, "a"));
  }

  @Test
  void previewId_whenTitleHasNoUsableCharacters_isRejected() {
    LogicalDatabase database = database(DDL_MASTER, DML_MASTER);

    assertEquals(ErrorCode.VALIDATION_FAILED, assertThrows(CoreException.class,
        () -> service.previewId(tempDir, database, ChangelogStream.DDL, "!!!")).getCode());
  }

  @Test
  void previewId_whenNoDmlRoot_throwsStreamUnavailable() {
    LogicalDatabase ddlOnly = database(DDL_MASTER, null);

    assertEquals(ErrorCode.CHANGELOG_STREAM_UNAVAILABLE, assertThrows(CoreException.class,
        () -> service.previewId(tempDir, ddlOnly, ChangelogStream.DML, "a")).getCode());
  }

  @Test
  void previewId_whenMasterIsBroken_throwsChangelogInvalid() throws Exception {
    Files.createDirectories(tempDir.resolve("ddl"));
    Files.writeString(tempDir.resolve(DDL_MASTER), "databaseChangeLog: [unclosed");

    assertEquals(ErrorCode.CHANGELOG_INVALID, assertThrows(CoreException.class,
        () -> service.previewId(tempDir, database(DDL_MASTER, null), ChangelogStream.DDL, "a")).getCode());
  }

  @Test
  void previewId_whenMasterLeavesTheProject_throwsPathOutsideRoot() throws Exception {
    Path project = Files.createDirectory(tempDir.resolve("project"));
    Files.createDirectory(tempDir.resolve("outside"));
    LogicalDatabase escaping = database("../outside/master.yaml", null);

    assertEquals(ErrorCode.PATH_OUTSIDE_ROOT, assertThrows(CoreException.class,
        () -> service.previewId(project, escaping, ChangelogStream.DDL, "a")).getCode());
  }

  @Test
  void previewId_whenMasterIncludesChangesets_countsThoseToo() throws Exception {
    Path changesets = Files.createDirectories(tempDir.resolve("ddl/changesets"));
    Files.writeString(changesets.resolve("a.yaml"), changesetYaml("2026121510-0004-a"));
    Files.writeString(tempDir.resolve(DDL_MASTER), """
        databaseChangeLog:
          - include:
              file: changesets/a.yaml
              relativeToChangelogFile: true
        """);

    assertEquals("2026121614-0005-b",
        service.previewId(tempDir, database(DDL_MASTER, null), ChangelogStream.DDL, "b"));
  }

  @Test
  void previewId_isOnlyAPreview_andWritesNothing() throws Exception {
    service.previewId(tempDir, database(DDL_MASTER, DML_MASTER), ChangelogStream.DDL, "a");

    assertTrue(isEmpty(tempDir));
  }

  // --- v11 Task 5: master wiring under the lock ---

  @ParameterizedTest
  @EnumSource(AuthoringFormat.class)
  void generateAndValidate_whenYamlMasterIsEmpty_includesTheNewFileAndListsIt(AuthoringFormat format)
      throws Exception {
    scaffold();

    GeneratedChangeset result = service.generateAndValidate(
        streamRequest(ChangelogStream.DDL, null, format, "DROP TABLE orders;"));

    String name = "2026121614-0001-add-orders" + format.extension();
    assertEquals("2026121614-0001-add-orders", result.changesetId());
    assertEquals(tempDir.toRealPath().resolve("ddl/changesets/" + name), result.file());
    assertEquals(tempDir.toRealPath().resolve(DDL_MASTER), result.master());
    String master = Files.readString(tempDir.resolve(DDL_MASTER));
    assertEquals(1, master.split("changesets/" + name, -1).length - 1);
    assertTrue(master.contains("relativeToChangelogFile: true"));
    assertEquals(EMPTY_MASTER, Files.readString(tempDir.resolve(DML_MASTER)));
    NormalizedChangeset listed = listed(DDL_MASTER).getFirst();
    assertEquals("2026121614-0001-add-orders", listed.key().id());
    assertTrue(listed.rollbackAvailable());
  }

  @Test
  void generateAndValidate_whenMasterHasContent_keepsItAndAppendsLast() throws Exception {
    Path master = tempDir.resolve(DDL_MASTER);
    Files.createDirectories(master.getParent().resolve("changesets"));
    Files.writeString(master.getParent().resolve("changesets/old.yaml"), changesetYaml("2026121510-0007-old"));
    String original = """
        # Master changelog, keep this comment
        databaseChangeLog:
          - include:
              file: changesets/old.yaml
              relativeToChangelogFile: true
        """;
    Files.writeString(master, original);

    GeneratedChangeset result = service.generateAndValidate(
        streamRequest(ChangelogStream.DDL, null, AuthoringFormat.XML, null));

    assertEquals("2026121614-0008-add-orders", result.changesetId());
    String edited = Files.readString(master);
    assertTrue(edited.startsWith(original));
    assertTrue(edited.contains("changesets/2026121614-0008-add-orders.xml"));
    assertEquals(List.of("2026121510-0007-old", "2026121614-0008-add-orders"),
        listed(DDL_MASTER).stream().map(changeset -> changeset.key().id()).toList());
  }

  @Test
  void generateAndValidate_whenMasterIsXml_includesTheFileBeforeTheClosingTag() throws Exception {
    Path master = tempDir.resolve("ddl/db.changelog-master.xml");
    Files.createDirectories(master.getParent());
    Files.writeString(master, """
        <?xml version="1.0" encoding="UTF-8"?>
        <databaseChangeLog xmlns="http://www.liquibase.org/xml/ns/dbchangelog"
                           xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
                           xsi:schemaLocation="http://www.liquibase.org/xml/ns/dbchangelog
                           http://www.liquibase.org/xml/ns/dbchangelog/dbchangelog-4.23.xsd">
            <!-- keep me -->
        </databaseChangeLog>
        """);
    LogicalDatabase database = database("ddl/db.changelog-master.xml", null);

    GeneratedChangeset result = service.generateAndValidate(new StreamAuthoringRequest(tempDir, database,
        ChangelogStream.DDL, "Add orders", null, AuthoringFormat.YAML, "tester", "comment", "SELECT 1", null));

    String edited = Files.readString(master);
    assertTrue(edited.contains("<!-- keep me -->"));
    assertTrue(edited.contains("<include file=\"changesets/2026121614-0001-add-orders.yaml\""));
    assertEquals(List.of("2026121614-0001-add-orders"), listed("ddl/db.changelog-master.xml").stream()
        .map(changeset -> changeset.key().id()).toList());
    assertEquals("2026121614-0001-add-orders", result.changesetId());
  }

  @Test
  void generateAndValidate_whenFileNameIsTyped_keepsItAndStillGeneratesTheId() throws Exception {
    scaffold();

    GeneratedChangeset result = service.generateAndValidate(
        streamRequest(ChangelogStream.DDL, "mine", AuthoringFormat.YAML, null));

    assertEquals("2026121614-0001-add-orders", result.changesetId());
    assertEquals("mine.yaml", result.file().getFileName().toString());
    assertTrue(Files.readString(tempDir.resolve(DDL_MASTER)).contains("changesets/mine.yaml"));
  }

  @Test
  void generateAndValidate_whenGeneratedIdAlreadyExistsInTheStream_isRefusedAndNothingChanges() throws Exception {
    scaffold();
    Path master = tempDir.resolve(DDL_MASTER);
    Files.writeString(master, changesetYaml("fixed-id"));
    String before = Files.readString(master);
    ChangesetAuthoringService clashing = new ChangesetAuthoringService(CLOCK, new MasterChangelogLocks(), new ChangesetIdGenerator() {
      @Override
      String id(Instant now, long sequence, String slug) {
        return "fixed-id";
      }
    });

    CoreException failure = assertThrows(CoreException.class, () -> clashing.generateAndValidate(
        streamRequest(ChangelogStream.DDL, null, AuthoringFormat.YAML, null)));

    assertEquals(ErrorCode.CHANGESET_ID_EXISTS, failure.getCode());
    assertEquals(before, Files.readString(master));
    assertFalse(Files.exists(tempDir.resolve("ddl/changesets")));
  }

  @Test
  void generateAndValidate_whenMasterFileIsMissing_isRefusedAndNothingIsWritten() throws Exception {
    assertFails(ErrorCode.VALIDATION_FAILED, streamRequest(ChangelogStream.DDL, null, AuthoringFormat.XML, null));

    assertTrue(isEmpty(tempDir));
  }

  @Test
  void generateAndValidate_whenMasterIsBroken_leavesMasterAndFilesAlone() throws Exception {
    Path master = tempDir.resolve(DDL_MASTER);
    Files.createDirectories(master.getParent());
    Files.writeString(master, "databaseChangeLog: [unclosed");

    assertFails(ErrorCode.CHANGELOG_INVALID, streamRequest(ChangelogStream.DDL, null, AuthoringFormat.XML, null));

    assertEquals("databaseChangeLog: [unclosed", Files.readString(master));
    assertFalse(Files.exists(tempDir.resolve("ddl/changesets")));
  }

  @Test
  void generateAndValidate_whenMasterIsSql_isUnsupportedAndNothingChanges() throws Exception {
    Path master = tempDir.resolve("ddl/main.sql");
    Files.createDirectories(master.getParent());
    Files.writeString(master, "--liquibase formatted sql\n");
    StreamAuthoringRequest request = new StreamAuthoringRequest(tempDir, database("ddl/main.sql", null),
        ChangelogStream.DDL, "Add orders", null, AuthoringFormat.XML, "tester", "comment", "SELECT 1", null);

    assertEquals(ErrorCode.CHANGELOG_MASTER_UNSUPPORTED,
        assertThrows(CoreException.class, () -> service.generateAndValidate(request)).getCode());

    assertEquals("--liquibase formatted sql\n", Files.readString(master));
    assertFalse(Files.exists(tempDir.resolve("ddl/changesets")));
  }

  @Test
  void generateAndValidate_whenMasterShapeIsNotRecognised_isUnsupportedAndNothingChanges() throws Exception {
    Path master = tempDir.resolve(DDL_MASTER);
    Files.createDirectories(master.getParent());
    String odd = changesetYaml("2026121510-0001-x") + "properties:\n  - property:\n      name: x\n      value: y\n";
    Files.writeString(master, odd);

    assertFails(ErrorCode.CHANGELOG_MASTER_UNSUPPORTED, streamRequest(ChangelogStream.DDL, null, AuthoringFormat.XML, null));

    assertEquals(odd, Files.readString(master));
    assertFalse(Files.exists(tempDir.resolve("ddl/changesets")));
  }

  /** A master editor whose {@code withInclude} returns the given edit; it never removes. */
  private static MasterChangelogEditor appending(UnaryOperator<String> edit) {
    return new MasterChangelogEditor() {
      @Override
      public String withInclude(String masterText, String relativeFile) {
        return edit.apply(masterText);
      }

      @Override
      public String withoutInclude(String masterText, String relativeFile) {
        throw new UnsupportedOperationException();
      }
    };
  }

  @Test
  void generateAndValidate_whenEditedMasterIsInvalid_restoresMasterAndRemovesTheFile() throws Exception {
    scaffold();
    byte[] before = Files.readAllBytes(tempDir.resolve(DDL_MASTER));
    ChangesetAuthoringService broken = new ChangesetAuthoringService(CLOCK, new MasterChangelogLocks(),
        new ChangesetIdGenerator(ZoneId.of("Asia/Jakarta")), master -> appending(text -> "databaseChangeLog: [unclosed"));

    CoreException failure = assertThrows(CoreException.class, () -> broken.generateAndValidate(
        streamRequest(ChangelogStream.DDL, null, AuthoringFormat.YAML, null)));

    assertEquals(ErrorCode.CHANGELOG_INVALID, failure.getCode());
    assertEquals(asList(before), asList(Files.readAllBytes(tempDir.resolve(DDL_MASTER))));
    assertTrue(isEmpty(tempDir.resolve("ddl/changesets")));
  }

  @Test
  void generateAndValidate_whenEditedMasterDoesNotListTheChangeset_restoresMasterAndRemovesTheFile()
      throws Exception {
    scaffold();
    byte[] before = Files.readAllBytes(tempDir.resolve(DDL_MASTER));
    ChangesetAuthoringService forgetful = new ChangesetAuthoringService(CLOCK, new MasterChangelogLocks(),
        new ChangesetIdGenerator(ZoneId.of("Asia/Jakarta")), master -> appending(text -> text + "# no include\n"));

    CoreException failure = assertThrows(CoreException.class, () -> forgetful.generateAndValidate(
        streamRequest(ChangelogStream.DDL, null, AuthoringFormat.YAML, null)));

    assertEquals(ErrorCode.CHANGELOG_INVALID, failure.getCode());
    assertEquals(asList(before), asList(Files.readAllBytes(tempDir.resolve(DDL_MASTER))));
    assertTrue(isEmpty(tempDir.resolve("ddl/changesets")));
  }

  @Test
  void generateAndValidate_whenChangesetFileIsInvalid_leavesTheMasterUntouched() throws Exception {
    scaffold();
    StreamAuthoringRequest request = new StreamAuthoringRequest(tempDir, database(DDL_MASTER, DML_MASTER),
        ChangelogStream.DDL, "Add orders", null, AuthoringFormat.XML, "tester", "comment", "SELECT '\u0001';", null);

    assertEquals(ErrorCode.CHANGELOG_INVALID,
        assertThrows(CoreException.class, () -> service.generateAndValidate(request)).getCode());
    assertEquals(EMPTY_MASTER, Files.readString(tempDir.resolve(DDL_MASTER)));
    assertTrue(isEmpty(tempDir.resolve("ddl/changesets")));
  }

  @Test
  void generateAndValidate_whenCalledConcurrently_includesEveryChangesetWithItsOwnSequence() throws Exception {
    scaffold();
    int threads = 8;
    ExecutorService pool = Executors.newFixedThreadPool(threads);
    CountDownLatch start = new CountDownLatch(1);
    List<Future<GeneratedChangeset>> futures = new ArrayList<>();
    try {
      for (int i = 0; i < threads; i++) {
        String title = "change " + i;
        AuthoringFormat format = i % 2 == 0 ? AuthoringFormat.XML : AuthoringFormat.YAML;
        Callable<GeneratedChangeset> task = () -> {
          start.await();
          return service.generateAndValidate(new StreamAuthoringRequest(tempDir, database(DDL_MASTER, DML_MASTER),
              ChangelogStream.DDL, title, null, format, "tester", "comment", "SELECT 1", null));
        };
        futures.add(pool.submit(task));
      }
      start.countDown();
      Set<String> sequences = new TreeSet<>();
      for (Future<GeneratedChangeset> future : futures) {
        sequences.add(future.get().changesetId().substring(11, 15));
      }
      assertEquals(Set.of("0001", "0002", "0003", "0004", "0005", "0006", "0007", "0008"), sequences);
    } finally {
      pool.shutdownNow();
    }

    List<String> ids = listed(DDL_MASTER).stream().map(changeset -> changeset.key().id()).toList();
    assertEquals(threads, ids.size());
    assertEquals(threads, Set.copyOf(ids).size());
  }

  private List<NormalizedChangeset> listed(String master) throws IOException {
    return new LiquibaseChangelogInspector().inspect(ConnectionId.random(), tempDir.toRealPath(), Path.of(master));
  }

  private static List<Byte> asList(byte[] bytes) {
    List<Byte> list = new ArrayList<>(bytes.length);
    for (byte value : bytes) {
      list.add(value);
    }
    return list;
  }

  /** Writes {@code <folder>/db.changelog-master.yaml} holding one changeset with {@code id}. */
  private void writeMaster(String folder, String id) throws IOException {
    Files.createDirectories(tempDir.resolve(folder));
    Files.writeString(tempDir.resolve(folder + "/db.changelog-master.yaml"), changesetYaml(id));
  }

  private static String changesetYaml(String id) {
    return """
        databaseChangeLog:
          - changeSet:
              id: "%s"
              author: tester
              changes:
                - sql:
                    sql: SELECT 1
        """.formatted(id);
  }

  private static LogicalDatabase database(String ddl, String dml) {
    return new LogicalDatabase(LogicalDatabaseId.random(), "orders",
        new ChangelogRoots(Path.of(ddl), dml == null ? null : Path.of(dml)));
  }

  private StreamAuthoringRequest streamRequest(ChangelogStream stream, String fileName, AuthoringFormat format,
      String rollbackSql) {
    return new StreamAuthoringRequest(tempDir, database(DDL_MASTER, DML_MASTER), stream, "Add orders", fileName,
        format, "tester", "comment", "CREATE TABLE orders (id INT);", rollbackSql);
  }

  private void assertFails(ErrorCode code, StreamAuthoringRequest request) {
    assertEquals(code,
        assertThrows(CoreException.class, () -> service.generateAndValidate(request)).getCode());
  }

  private static final String EMPTY_MASTER = "databaseChangeLog: []\n";

  /** Writes empty YAML masters for both streams, as the v10 scaffold does. */
  private void scaffold() throws IOException {
    for (String master : new String[] {DDL_MASTER, DML_MASTER}) {
      Files.createDirectories(tempDir.resolve(master).getParent());
      Files.writeString(tempDir.resolve(master), EMPTY_MASTER);
    }
  }

  private static boolean rollbackAvailable(Path changesetFile) {
    return new LiquibaseChangelogInspector()
        .inspect(ConnectionId.random(), changesetFile.getParent(), changesetFile.getFileName())
        .getFirst().rollbackAvailable();
  }

  private static boolean isEmpty(Path folder) throws IOException {
    try (var entries = Files.list(folder)) {
      return entries.findAny().isEmpty();
    }
  }
}
