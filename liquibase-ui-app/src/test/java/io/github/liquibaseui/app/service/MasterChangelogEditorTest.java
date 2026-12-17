package io.github.liquibaseui.app.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.error.ErrorCode;
import io.github.liquibaseui.engine.liquibase.changelog.LiquibaseChangelogInspector;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class MasterChangelogEditorTest {

  private static final String YAML_SCAFFOLD = """
      # Master changelog. It has no changesets yet, so nothing is recorded in the tracking tables.
      # To start: add SQL to changesets/0001-example.yaml, then replace the line below with the include.
      databaseChangeLog: []
      # databaseChangeLog:
      #   - include:
      #       file: changesets/0001-example.yaml
      #       relativeToChangelogFile: true
      """;

  private static final String XML_SCAFFOLD = """
      <?xml version="1.0" encoding="UTF-8"?>
      <databaseChangeLog
          xmlns="http://www.liquibase.org/xml/ns/dbchangelog"
          xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
          xsi:schemaLocation="http://www.liquibase.org/xml/ns/dbchangelog
              http://www.liquibase.org/xml/ns/dbchangelog/dbchangelog-latest.xsd">

        <!--
          Master changelog. It has no changesets yet.

          <include file="changesets/0001-example.xml" relativeToChangelogFile="true"/>
        -->

      </databaseChangeLog>
      """;

  private static final String FILE_A = "changesets/2026121614-0001-a.yaml";
  private static final String FILE_B = "changesets/2026121614-0002-b.xml";

  @TempDir
  Path tempDir;

  private final MasterChangelogEditor yaml = MasterChangelogEditor.forMaster(Path.of("db.changelog-master.yaml"));
  private final MasterChangelogEditor xml = MasterChangelogEditor.forMaster(Path.of("db.changelog-master.xml"));

  // --- factory ---

  @Test
  void forMaster_whenYamlOrYmlOrXml_returnsEditorForFormat() {
    assertInstanceOf(MasterChangelogEditor.Yaml.class, MasterChangelogEditor.forMaster(Path.of("m.yml")));
    assertInstanceOf(MasterChangelogEditor.Yaml.class, MasterChangelogEditor.forMaster(Path.of("ddl/M.YAML")));
    assertInstanceOf(MasterChangelogEditor.Xml.class, MasterChangelogEditor.forMaster(Path.of("m.xml")));
  }

  @ParameterizedTest
  @ValueSource(strings = {"master.sql", "master.json", "master", "master.yaml.bak"})
  void forMaster_whenOtherExtension_throwsUnsupported(String name) {
    assertUnsupported(() -> MasterChangelogEditor.forMaster(Path.of(name)));
  }

  // --- YAML ---

  @Test
  void withInclude_whenYamlEmptyList_replacesLineAndKeepsComments() {
    String result = yaml.withInclude(YAML_SCAFFOLD, FILE_A);

    assertEquals("""
        # Master changelog. It has no changesets yet, so nothing is recorded in the tracking tables.
        # To start: add SQL to changesets/0001-example.yaml, then replace the line below with the include.
        databaseChangeLog:
          - include:
              file: changesets/2026121614-0001-a.yaml
              relativeToChangelogFile: true
        # databaseChangeLog:
        #   - include:
        #       file: changesets/0001-example.yaml
        #       relativeToChangelogFile: true
        """, result);
  }

  @Test
  void withInclude_whenYamlEmptyListWithComment_keepsTheComment() {
    String result = yaml.withInclude("databaseChangeLog: [ ]  # none yet\n", FILE_A);

    assertEquals("""
        databaseChangeLog: # none yet
          - include:
              file: changesets/2026121614-0001-a.yaml
              relativeToChangelogFile: true
        """, result);
  }

  @Test
  void withInclude_whenYamlTwoSpaceList_appendsAtEndAfterComments() {
    String master = """
        databaseChangeLog:
          - include:
              file: changesets/a.yaml
              relativeToChangelogFile: true
        # trailing comment
        """;

    String result = yaml.withInclude(master, FILE_B);

    assertEquals(master + """
          - include:
              file: changesets/2026121614-0002-b.xml
              relativeToChangelogFile: true
        """, result);
  }

  @Test
  void withInclude_whenYamlFourSpaceList_usesTheExistingIndent() {
    String master = """
        databaseChangeLog:
            - include:
                  file: changesets/a.yaml
                  relativeToChangelogFile: true
        """;

    String result = yaml.withInclude(master, FILE_A);

    assertTrue(result.startsWith(master));
    assertEquals("""
            - include:
                file: changesets/2026121614-0001-a.yaml
                relativeToChangelogFile: true
        """, result.substring(master.length()));
  }

  @Test
  void withInclude_whenYamlListAtColumnZero_appendsAtColumnZero() {
    String master = """
        databaseChangeLog:
        - changeSet:
            id: "1"
            author: "x"
            changes: []
        """;

    String result = yaml.withInclude(master, FILE_A);

    assertTrue(result.endsWith("""
        - include:
            file: changesets/2026121614-0001-a.yaml
            relativeToChangelogFile: true
        """));
  }

  @Test
  void withInclude_whenYamlHasNoFinalNewline_addsOne() {
    String result = yaml.withInclude("databaseChangeLog:\n  - include:\n      file: a.yaml", FILE_A);

    assertEquals("""
        databaseChangeLog:
          - include:
              file: a.yaml
          - include:
              file: changesets/2026121614-0001-a.yaml
              relativeToChangelogFile: true
        """, result);
  }

  @Test
  void withInclude_whenYamlUsesCrlf_keepsCrlfEverywhere() {
    String master = YAML_SCAFFOLD.replace("\n", "\r\n");

    String result = yaml.withInclude(master, FILE_A);

    assertEquals(result.length() - result.replace("\r", "").length(), result.split("\n", -1).length - 1);
    assertEquals(result.replace("\r\n", "\n"), yaml.withInclude(YAML_SCAFFOLD, FILE_A));
  }

  @Test
  void withInclude_whenYamlBlockListHasCrlf_appendsWithCrlf() {
    String master = "databaseChangeLog:\r\n  - include:\r\n      file: a.yaml\r\n";

    String result = yaml.withInclude(master, FILE_A);

    assertEquals(master + "  - include:\r\n      file: changesets/2026121614-0001-a.yaml\r\n"
        + "      relativeToChangelogFile: true\r\n", result);
  }

  @Test
  void withInclude_whenFileNeedsQuoting_quotesIt() {
    String result = yaml.withInclude(YAML_SCAFFOLD, "changesets/a b: \"x\".yaml");

    assertTrue(result.contains("file: \"changesets/a b: \\\"x\\\".yaml\""));
  }

  @Test
  void withInclude_whenYamlUntouchedLines_staysByteIdentical() {
    String result = yaml.withInclude(YAML_SCAFFOLD, FILE_A);

    List<String> original = YAML_SCAFFOLD.lines().filter(line -> !line.startsWith("databaseChangeLog")).toList();
    assertTrue(result.lines().toList().containsAll(original));
  }

  @ParameterizedTest
  @ValueSource(strings = {
      "",
      "# only a comment\n",
      "databaseChangeLog:\n",
      "databaseChangeLog:\n# nothing else\n",
      "databaseChangeLog: [a, b]\n",
      "databaseChangeLog: {}\n",
      "databaseChangeLog : []\n",
      "databaseChangeLog:\n  key: value\n",
      "databaseChangeLog:\n  - include:\n      file: a.yaml\nother: 1\n",
      "databaseChangeLog:\n\t- include:\n\t    file: a.yaml\n",
      "databaseChangeLog: []\ndatabaseChangeLog: []\n",
      "databaseChangeLog:\n  - include:\n      file: a.yaml\n---\nx: 1\n",
      "other: 1\n"
  })
  void withInclude_whenYamlShapeNotRecognised_throwsUnsupported(String master) {
    assertUnsupported(() -> yaml.withInclude(master, FILE_A));
  }

  // --- XML ---

  @Test
  void withInclude_whenXmlScaffold_insertsBeforeClosingTagAndKeepsComment() {
    String result = xml.withInclude(XML_SCAFFOLD, FILE_B);

    assertEquals(XML_SCAFFOLD.replace("</databaseChangeLog>",
        "    <include file=\"changesets/2026121614-0002-b.xml\" relativeToChangelogFile=\"true\"/>\n"
            + "</databaseChangeLog>"), result);
  }

  @Test
  void withInclude_whenXmlHasIncludes_appendsAsLast() {
    String first = xml.withInclude(XML_SCAFFOLD, FILE_A);

    String second = xml.withInclude(first, FILE_B);

    int a = second.indexOf("2026121614-0001-a.yaml\" relativeToChangelogFile");
    int b = second.indexOf("2026121614-0002-b.xml\" relativeToChangelogFile");
    assertTrue(a > 0 && b > a);
    assertEquals(1, second.split("</databaseChangeLog>", -1).length - 1);
  }

  @Test
  void withInclude_whenXmlClosingTagSharesALine_putsIncludeOnItsOwnLine() {
    String result = xml.withInclude("<databaseChangeLog><changeSet id=\"1\" author=\"a\"/></databaseChangeLog>\n", FILE_A);

    assertEquals("<databaseChangeLog><changeSet id=\"1\" author=\"a\"/>\n"
        + "    <include file=\"changesets/2026121614-0001-a.yaml\" relativeToChangelogFile=\"true\"/>\n"
        + "</databaseChangeLog>\n", result);
  }

  @Test
  void withInclude_whenXmlUsesCrlf_keepsCrlf() {
    String result = xml.withInclude(XML_SCAFFOLD.replace("\n", "\r\n"), FILE_B);

    assertEquals(xml.withInclude(XML_SCAFFOLD, FILE_B).replace("\n", "\r\n"), result);
  }

  @Test
  void withInclude_whenXmlFileHasSpecialCharacters_escapesTheAttribute() {
    String result = xml.withInclude(XML_SCAFFOLD, "changesets/a&b\"c<d>.xml");

    assertTrue(result.contains("file=\"changesets/a&amp;b&quot;c&lt;d&gt;.xml\""));
  }

  @ParameterizedTest
  @ValueSource(strings = {
      "",
      "<databaseChangeLog/>",
      "<databaseChangeLog xmlns=\"x\"/>\n",
      "<root></root>",
      "<!-- </databaseChangeLog> -->\n<databaseChangeLog/>"
  })
  void withInclude_whenXmlShapeNotRecognised_throwsUnsupported(String master) {
    assertUnsupported(() -> xml.withInclude(master, FILE_B));
  }

  // --- withoutInclude: XML ---

  private static final String XML_A = "<include file=\"changesets/a.xml\" relativeToChangelogFile=\"true\"/>";

  @Test
  void withoutInclude_whenXmlIncludeOnItsOwnLine_removesTheLine() {
    String added = xml.withInclude(XML_SCAFFOLD, FILE_B);

    assertEquals(XML_SCAFFOLD, xml.withoutInclude(added, FILE_B));
  }

  @Test
  void withoutInclude_whenXmlIncludeSharesALine_removesOnlyTheElement() {
    String master = "<databaseChangeLog><changeSet id=\"1\" author=\"a\"/>" + XML_A + "</databaseChangeLog>\n";

    assertEquals("<databaseChangeLog><changeSet id=\"1\" author=\"a\"/></databaseChangeLog>\n",
        xml.withoutInclude(master, "changesets/a.xml"));
  }

  @Test
  void withoutInclude_whenXmlUsesCrlf_keepsCrlf() {
    String master = XML_SCAFFOLD.replace("\n", "\r\n");

    assertEquals(master, xml.withoutInclude(xml.withInclude(master, FILE_B), FILE_B));
  }

  @Test
  void withoutInclude_whenXmlIncludeSpansLinesWithSingleQuotes_removesIt() {
    String master = """
        <databaseChangeLog>
            <include
                relativeToChangelogFile='true'
                file='changesets/a.xml' />
        </databaseChangeLog>
        """;

    assertEquals("<databaseChangeLog>\n</databaseChangeLog>\n", xml.withoutInclude(master, "changesets/a.xml"));
  }

  @Test
  void withoutInclude_whenXmlFileWasEscaped_matchesTheRawName() {
    String file = "changesets/a&b\"c<d>.xml";

    assertEquals(XML_SCAFFOLD, xml.withoutInclude(xml.withInclude(XML_SCAFFOLD, file), file));
  }

  @Test
  void withoutInclude_whenXmlSameIncludeAlsoInComment_keepsTheComment() {
    String master = "<databaseChangeLog>\n  <!-- " + XML_A + " -->\n  " + XML_A + "\n</databaseChangeLog>\n";

    assertEquals("<databaseChangeLog>\n  <!-- " + XML_A + " -->\n</databaseChangeLog>\n",
        xml.withoutInclude(master, "changesets/a.xml"));
  }

  @ParameterizedTest
  @ValueSource(strings = {
      "<databaseChangeLog/>",
      "<databaseChangeLog>\n<!-- <include file=\"changesets/a.xml\"/> -->\n</databaseChangeLog>\n",
      "<databaseChangeLog>\n<include file=\"changesets/a.xml\"/>\n<include file=\"changesets/a.xml\"/>\n</databaseChangeLog>\n",
      "<databaseChangeLog>\n<includeAll path=\"changesets\"/>\n</databaseChangeLog>\n",
      "<databaseChangeLog>\n<include file=\"changesets/a.xml\"></include>\n</databaseChangeLog>\n",
      "<databaseChangeLog>\n<include file=\"other/changesets/a.xml\"/>\n</databaseChangeLog>\n"
  })
  void withoutInclude_whenXmlHasNoSingleMatch_throwsUnsupported(String master) {
    assertUnsupported(() -> xml.withoutInclude(master, "changesets/a.xml"));
  }

  // --- withoutInclude: YAML ---

  @ParameterizedTest
  @ValueSource(strings = {"\n", "\r\n"})
  void withoutInclude_whenYamlAfterWithInclude_returnsOriginalText(String separator) {
    String scaffold = YAML_SCAFFOLD.replace("\n", separator);
    String one = yaml.withInclude(scaffold, FILE_A);
    String two = yaml.withInclude(one, FILE_B);

    assertEquals(one, yaml.withoutInclude(two, FILE_B));
    assertEquals(scaffold, yaml.withoutInclude(one, FILE_A));
  }

  @ParameterizedTest
  @ValueSource(ints = {0, 2, 4})
  void withoutInclude_whenYamlFirstOfTwo_keepsCommentsAndTheOtherEntry(int indent) {
    String pad = " ".repeat(indent);
    String second = pad + "- include:\n" + pad + "    file: changesets/b.yaml\n";
    String master = "databaseChangeLog:\n"
        + pad + "- include: # first\n"
        + pad + "    relativeToChangelogFile: true\n"
        + "\n"
        + pad + "    file: 'changesets/a.yaml'  # a\n"
        + "# about b\n"
        + second;

    assertEquals("databaseChangeLog:\n# about b\n" + second, yaml.withoutInclude(master, "changesets/a.yaml"));
  }

  @Test
  void withoutInclude_whenYamlLastItemRemoved_writesEmptyListAndKeepsComments() {
    String master = """
        databaseChangeLog: # main
          # keep me
          - include:
              file: "changesets/a.yaml"
        """;

    assertEquals("databaseChangeLog: [] # main\n  # keep me\n", yaml.withoutInclude(master, "changesets/a.yaml"));
  }

  @Test
  void withoutInclude_whenFileNeededQuoting_matchesTheRawName() {
    String file = "changesets/a b: \"x\".yaml";

    assertEquals(YAML_SCAFFOLD, yaml.withoutInclude(yaml.withInclude(YAML_SCAFFOLD, file), file));
  }

  @ParameterizedTest
  @ValueSource(strings = {
      "databaseChangeLog: []\n",
      "databaseChangeLog:\n  - include:\n      file: changesets/b.yaml\n",
      "databaseChangeLog:\n  - include:\n      file: changesets/a.yaml\n  - include:\n      file: changesets/a.yaml\n",
      "databaseChangeLog:\n  - include: {file: changesets/a.yaml}\n",
      "databaseChangeLog:\n  - includeAll:\n      path: changesets\n",
      "databaseChangeLog:\n  # - include:\n  #     file: changesets/a.yaml\n  - changeSet:\n      id: 1\n",
      "databaseChangeLog:\n  - include:\n      file: changesets/a.yaml\nother: 1\n"
  })
  void withoutInclude_whenYamlHasNoSingleMatch_throwsUnsupported(String master) {
    assertUnsupported(() -> yaml.withoutInclude(master, "changesets/a.yaml"));
  }

  // --- arguments ---

  @Test
  void withInclude_whenFileBlankOrMultiLine_throwsIllegalArgument() {
    assertThrows(IllegalArgumentException.class, () -> yaml.withInclude(YAML_SCAFFOLD, " "));
    assertThrows(IllegalArgumentException.class, () -> xml.withInclude(XML_SCAFFOLD, "a\nb.xml"));
    assertThrows(NullPointerException.class, () -> yaml.withInclude(null, FILE_A));
    assertThrows(NullPointerException.class, () -> yaml.withInclude(YAML_SCAFFOLD, null));
  }

  // --- Liquibase accepts the edited masters (AC7, AC8) ---

  @Test
  void withInclude_whenYamlScaffoldEdited_liquibaseListsTheChangeset() throws Exception {
    write("ddl/changesets/2026121614-0001-a.yaml", """
        databaseChangeLog:
          - changeSet:
              id: "2026121614-0001-a"
              author: "tester"
              changes:
                - sql:
                    sql: SELECT 1
        """);
    write("ddl/db.changelog-master.yaml", yaml.withInclude(YAML_SCAFFOLD, FILE_A));

    assertListed("ddl/db.changelog-master.yaml", "2026121614-0001-a");
  }

  @Test
  void withInclude_whenXmlScaffoldEditedTwice_liquibaseListsBothInOrder() throws Exception {
    write("dml/changesets/a.xml", xmlChangeset("first"));
    write("dml/changesets/b.xml", xmlChangeset("second"));
    String master = xml.withInclude(xml.withInclude(XML_SCAFFOLD, "changesets/a.xml"), "changesets/b.xml");
    write("dml/db.changelog-master.xml", master);

    assertListed("dml/db.changelog-master.xml", "first", "second");
  }

  private static String xmlChangeset(String id) {
    return """
        <?xml version="1.0" encoding="UTF-8"?>
        <databaseChangeLog xmlns="http://www.liquibase.org/xml/ns/dbchangelog"
                           xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
                           xsi:schemaLocation="http://www.liquibase.org/xml/ns/dbchangelog
                           http://www.liquibase.org/xml/ns/dbchangelog/dbchangelog-4.23.xsd">
            <changeSet id="%s" author="tester">
                <sql>SELECT 1</sql>
            </changeSet>
        </databaseChangeLog>
        """.formatted(id);
  }

  private void write(String relative, String text) throws Exception {
    Path file = tempDir.resolve(relative);
    Files.createDirectories(file.getParent());
    Files.writeString(file, text);
  }

  private void assertListed(String master, String... ids) {
    var inspector = new LiquibaseChangelogInspector();
    var validation = inspector.validate(ConnectionId.random(), tempDir, Path.of(master));
    assertTrue(validation.valid(), validation.message());
    var listed = inspector.inspect(ConnectionId.random(), tempDir, Path.of(master)).stream()
        .map(changeset -> changeset.key().id())
        .toList();
    assertEquals(List.of(ids), listed);
  }

  private static void assertUnsupported(org.junit.jupiter.api.function.Executable executable) {
    CoreException exception = assertThrows(CoreException.class, executable);
    assertEquals(ErrorCode.CHANGELOG_MASTER_UNSUPPORTED, exception.getCode());
  }
}
