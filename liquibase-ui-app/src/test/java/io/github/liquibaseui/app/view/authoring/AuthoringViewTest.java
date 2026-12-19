package io.github.liquibaseui.app.view.authoring;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.vaadin.browserless.SpringBrowserlessTest;
import com.vaadin.flow.component.badge.Badge;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.card.Card;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.textfield.TextField;
import io.github.liquibaseui.app.TestServerDirectories;
import io.github.liquibaseui.app.bootstrap.LiquibaseUiApplication;
import io.github.liquibaseui.app.service.ChangelogStream;
import io.github.liquibaseui.app.service.ChangesetAuthoringService.AuthoringFormat;
import io.github.liquibaseui.app.session.ProjectSession;
import io.github.liquibaseui.app.ui.BackgroundTasks;
import io.github.liquibaseui.app.view.changelogs.ChangelogsView;
import io.github.liquibaseui.app.view.overview.OverviewView;
import io.github.liquibaseui.core.domain.project.Environment;
import io.github.liquibaseui.core.domain.project.EnvironmentId;
import io.github.liquibaseui.core.domain.project.EnvironmentRank;
import io.github.liquibaseui.core.domain.project.ChangelogRoots;
import io.github.liquibaseui.core.domain.project.LogicalDatabase;
import io.github.liquibaseui.core.domain.project.LogicalDatabaseId;
import io.github.liquibaseui.core.domain.project.Project;
import io.github.liquibaseui.core.domain.project.ProjectId;
import io.github.liquibaseui.core.port.GitStatusPort;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Executor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * AC20 on Changeset authoring, and docs/v11 AC1-AC4, AC11, AC12, AC14: metadata, then SQL; the
 * changeset is written into the selected logical database's DDL or DML stream only, never over an
 * existing file, and the validation result is shown.
 */
@SpringBootTest(classes = LiquibaseUiApplication.class)
@Import(AuthoringViewTest.InlineBackgroundTasks.class)
@WithMockUser(username = "olivia", roles = "OPERATOR")
class AuthoringViewTest extends SpringBrowserlessTest {

  private static final TestServerDirectories DIRECTORIES = TestServerDirectories.create("lbui-authoring");

  @MockitoBean
  private GitStatusPort gitStatusPort;

  @Autowired
  private ApplicationContext context;

  private Path root;

  @DynamicPropertySource
  static void serverDirectories(DynamicPropertyRegistry registry) {
    DIRECTORIES.register(registry);
  }

  /** Runs background work inline, so results reach the UI within the test call. */
  @TestConfiguration
  static class InlineBackgroundTasks {
    @Bean
    @Primary
    BackgroundTasks inlineBackgroundTasks() {
      return new BackgroundTasks((Executor) Runnable::run);
    }
  }

  private static final String ID_PATTERN = "\\d{10}-0001-add-orders-table";
  private static final String EMPTY_MASTER = "databaseChangeLog: []\n";

  @BeforeEach
  void openProject() throws IOException {
    when(gitStatusPort.status(any(), any())).thenReturn(new GitStatusPort.GitStatus(Optional.of("main"), 0, false));
    root = Files.createDirectories(DIRECTORIES.workspaceRoot().toRealPath().resolve("orders-" + System.nanoTime()));
    openProject(true, false);
  }

  /** Re-opens the project with one logical database whose masters exist on disk. */
  private void openProject(boolean withDdl, boolean withDml) throws IOException {
    ChangelogRoots roots = new ChangelogRoots(Path.of("ddl/db.changelog-master.yaml"),
        withDml ? Path.of("dml/db.changelog-master.yaml") : null);
    if (withDdl) {
      Files.writeString(Files.createDirectories(root.resolve("ddl")).resolve("db.changelog-master.yaml"), EMPTY_MASTER);
    }
    if (withDml) {
      Files.writeString(Files.createDirectories(root.resolve("dml")).resolve("db.changelog-master.yaml"), EMPTY_MASTER);
    }
    List<LogicalDatabase> databases =
        withDdl ? List.of(new LogicalDatabase(LogicalDatabaseId.random(), "orders", roots)) : List.of();
    Project project = new Project(ProjectId.random(), "orders", 1, root,
        List.of(new Environment(EnvironmentId.random(), "staging", new EnvironmentRank(1), false)), databases, List.of());
    context.getBean(ProjectSession.class).open(project, root);
  }

  @Test
  void stepOne_hasRequiredStreamSelect_withDdlPreselected_andDmlDisabledWithoutDmlRoot() {
    navigate(AuthoringView.class);
    Select<ChangelogStream> stream = stream();

    assertThat(stream.getValue()).isEqualTo(ChangelogStream.DDL);
    assertThat(stream.isRequiredIndicatorVisible()).isTrue();
    assertThat(stream.getListDataView().getItems()).containsExactly(ChangelogStream.DDL, ChangelogStream.DML);
    assertThat(stream.getItemEnabledProvider().test(ChangelogStream.DDL)).isTrue();
    assertThat(stream.getItemEnabledProvider().test(ChangelogStream.DML)).isFalse();
    assertThat(stream.getHelperText()).isEqualTo("This logical database has no DML changelog.");
  }

  @Test
  void stepContainers_haveNoInlineWidth_soThePanelMarginKeepsThemInsideTheCard() {
    navigate(AuthoringView.class);

    // The SQL step is hidden on step 1, so look the steps up in the card's children, not by visible id.
    List<VerticalLayout> steps = $(Card.class).id("authoring-panel").getChildren()
        .filter(VerticalLayout.class::isInstance).map(VerticalLayout.class::cast).toList();
    assertThat(steps).extracting(step -> step.getId().orElse("")).containsExactly("authoring-step-metadata", "authoring-step-sql");
    assertThat(steps).allSatisfy(step -> assertThat(step.getElement().getStyle().get("width")).isNull());
  }

  @Test
  void wizard_writesIntoTheDdlStream_includesItInTheMaster_andShowsItIsValid() throws IOException {
    navigate(AuthoringView.class);
    assertThat($(TextArea.class).withId("authoring-sql").exists()).as("step 1").isFalse();
    assertThat(field("authoring-author").getValue()).isEqualTo("olivia");
    assertThat(field("authoring-changeset-id").isReadOnly()).isTrue();
    assertThat(field("authoring-file-name").getHelperText())
        .isEqualTo("A new file in ddl/changesets/. Existing files are never replaced.");
    test(field("authoring-title")).setValue("Add Orders Table");
    test(field("authoring-comment")).setValue("add region");

    String id = field("authoring-changeset-id").getValue();
    assertThat(id).matches(ID_PATTERN);
    assertThat(field("authoring-file-name").getValue()).isEqualTo(id + ".xml");
    click("authoring-next");

    assertThat($(TextField.class).withId("authoring-file-name").exists()).as("step 2").isFalse();
    assertThat($(Paragraph.class).id("authoring-target").getText())
        .isEqualTo("Writes ddl/changesets/" + id + ".xml in the project and adds it to ddl/db.changelog-master.yaml. "
            + "Nothing runs against a database.");
    assertThat($(TextArea.class).id("authoring-sql").getLabel()).isEqualTo("Migrate SQL");
    assertThat($(TextArea.class).id("authoring-rollback-sql").isRequiredIndicatorVisible()).isFalse();
    test($(TextArea.class).id("authoring-sql")).setValue("ALTER TABLE orders ADD COLUMN region VARCHAR(64);");
    test($(TextArea.class).id("authoring-rollback-sql")).setValue("ALTER TABLE orders DROP COLUMN region;");
    click("authoring-generate");

    assertThat(Files.readString(root.resolve("ddl/changesets/" + id + ".xml")))
        .contains("id=\"" + id + "\"", "author=\"olivia\"", "ADD COLUMN region", "<rollback>", "DROP COLUMN region");
    assertThat(Files.readString(root.resolve("ddl/db.changelog-master.yaml")))
        .contains("changesets/" + id + ".xml");
    assertRedirected(OverviewView.class, "Written to ddl/changesets/" + id + ".xml as changeset " + id
        + ", and added to ddl/db.changelog-master.yaml.");
  }

  @Test
  void emptyRollback_isAccepted_andWritesNoRollbackBlock() throws IOException {
    navigate(AuthoringView.class);
    test(field("authoring-title")).setValue("Add Orders Table");
    test(field("authoring-comment")).setValue("add region");
    click("authoring-next");
    test($(TextArea.class).id("authoring-sql")).setValue("SELECT 1;");
    click("authoring-generate");

    assertThat(getCurrentView()).isInstanceOf(OverviewView.class);
    try (var files = Files.list(root.resolve("ddl/changesets"))) {
      assertThat(Files.readString(files.findFirst().orElseThrow())).doesNotContain("rollback");
    }
  }

  @Test
  void dmlStream_writesIntoTheDmlFolder_andNumbersItSeparately() throws IOException {
    openProject(true, true);
    navigate(AuthoringView.class);
    test(stream()).selectItem("DML");
    assertThat(field("authoring-file-name").getHelperText()).startsWith("A new file in dml/changesets/.");
    test(field("authoring-title")).setValue("Add Orders Table");
    test(field("authoring-comment")).setValue("seed");
    click("authoring-next");
    test($(TextArea.class).id("authoring-sql")).setValue("SELECT 1;");
    click("authoring-generate");

    String file = Files.list(root.resolve("dml/changesets")).findFirst().orElseThrow().getFileName().toString();
    assertThat(file).matches(ID_PATTERN + "\\.xml");
    assertThat(root.resolve("ddl/changesets")).doesNotExist();
    String id = file.substring(0, file.length() - ".xml".length());
    assertRedirected(ChangelogsView.class, "Written to dml/changesets/" + file + " as changeset " + id
        + ", and added to dml/db.changelog-master.yaml.");
  }

  @Test
  void changingStream_changesTheFolderHelper_andTheIdFollows() throws IOException {
    openProject(true, true);
    navigate(AuthoringView.class);
    test(field("authoring-title")).setValue("Add Orders Table");
    assertThat(field("authoring-file-name").getHelperText()).startsWith("A new file in ddl/changesets/.");

    test(stream()).selectItem("DML");

    assertThat(field("authoring-file-name").getHelperText()).startsWith("A new file in dml/changesets/.");
    assertThat(field("authoring-changeset-id").getValue()).matches(ID_PATTERN);
  }

  @Test
  void fileName_followsTheIdAndFormat_untilTheUserEditsIt() {
    navigate(AuthoringView.class);
    test(field("authoring-title")).setValue("Add Orders Table");
    String id = field("authoring-changeset-id").getValue();
    @SuppressWarnings("unchecked")
    Select<AuthoringFormat> format = $(Select.class).id("authoring-format");

    test(format).selectItem("YAML");
    assertThat(field("authoring-file-name").getValue()).isEqualTo(id + ".yaml");
    test(field("authoring-title")).setValue("Add Customers");
    assertThat(field("authoring-file-name").getValue()).endsWith("-add-customers.yaml");

    test(field("authoring-file-name")).setValue("my-change.yaml");
    test(field("authoring-title")).setValue("Something else");
    assertThat(field("authoring-file-name").getValue()).as("an edited name is kept").isEqualTo("my-change.yaml");
    test(format).selectItem("XML");
    assertThat(field("authoring-file-name").getValue()).isEqualTo("my-change.xml");
  }

  @Test
  void editedFileName_getsTheFormatExtension_andIsWritten() {
    navigate(AuthoringView.class);
    test(field("authoring-title")).setValue("Add Orders Table");
    test(field("authoring-comment")).setValue("add region");
    test(field("authoring-file-name")).setValue("orders-region");
    click("authoring-next");
    assertThat($(Paragraph.class).id("authoring-target").getText())
        .startsWith("Writes ddl/changesets/orders-region.xml in the project and adds it to ddl/db.changelog-master.yaml.");
    test($(TextArea.class).id("authoring-sql")).setValue("SELECT 1;");
    click("authoring-generate");

    assertThat(root.resolve("ddl/changesets/orders-region.xml")).exists();
  }

  @Test
  void missingMetadataOrSql_isMarked_andDoesNotProceed() {
    navigate(AuthoringView.class);
    click("authoring-next");

    assertThat(field("authoring-title").isInvalid()).isTrue();
    assertThat(field("authoring-comment").isInvalid()).isTrue();
    assertThat(field("authoring-author").isInvalid()).isFalse();
    assertThat($(TextArea.class).withId("authoring-sql").exists()).isFalse();

    test(field("authoring-title")).setValue("Add Orders Table");
    test(field("authoring-comment")).setValue("add region");
    click("authoring-next");
    click("authoring-generate");
    assertThat($(TextArea.class).id("authoring-sql").isInvalid()).isTrue();
    assertThat(root.resolve("ddl/changesets")).doesNotExist();
  }

  @Test
  void titleWithoutUsableCharacters_isRefusedInline() {
    navigate(AuthoringView.class);
    test(field("authoring-title")).setValue("!!!");
    test(field("authoring-comment")).setValue("add region");

    assertThat(field("authoring-changeset-id").getValue()).isEmpty();
    assertThat(field("authoring-title").isInvalid()).isTrue();
    click("authoring-next");
    assertThat(field("authoring-title").isInvalid()).isTrue();
    assertThat(field("authoring-title").getErrorMessage())
        .isEqualTo("The title needs at least one letter or digit. It becomes part of the changeset id.");
    assertThat($(TextArea.class).withId("authoring-sql").exists()).isFalse();
  }

  @Test
  void unusableFileName_isRejectedOnStepOne_withTheReason() throws IOException {
    Files.writeString(Files.createDirectories(root.resolve("ddl/changesets")).resolve("taken.xml"), "keep");
    navigate(AuthoringView.class);
    test(field("authoring-title")).setValue("Add Orders Table");
    test(field("authoring-comment")).setValue("add region");

    String invalid = "Use a bare file name of letters, digits, dots, dashes or underscores. No folders, and no leading dot.";
    assertFileNameRejected("a/b.xml", invalid);
    assertFileNameRejected("..", invalid);
    assertFileNameRejected(".hidden", invalid);
    assertFileNameRejected("taken", "This file already exists. Choose another name.");
    assertThat(root.resolve("ddl/changesets/taken.xml")).hasContent("keep");
  }

  @Test
  void fileAppearingAfterStepOne_isNotReplaced() throws IOException {
    navigate(AuthoringView.class);
    test(field("authoring-title")).setValue("Add Orders Table");
    test(field("authoring-comment")).setValue("add region");
    test(field("authoring-file-name")).setValue("late");
    click("authoring-next");
    Path file = Files.createDirectories(root.resolve("ddl/changesets")).resolve("late.xml");
    Files.writeString(file, "keep");
    test($(TextArea.class).id("authoring-sql")).setValue("SELECT 1;");
    click("authoring-generate");

    assertThat(test($(Notification.class).last()).getText())
        .isEqualTo("The request is not valid. Check the input and try again.");
    assertThat(file).hasContent("keep");
    assertThat($(Button.class).id("authoring-generate").isEnabled()).isTrue();
  }

  @Test
  void invalidChangelog_isShown_leavesNothingBehind_andKeepsTheInputForCorrection() throws IOException {
    navigate(AuthoringView.class);
    test(field("authoring-title")).setValue("Add Orders Table");
    test(field("authoring-comment")).setValue("add region");
    click("authoring-next");
    test($(TextArea.class).id("authoring-sql")).setValue("SELECT '\u0001';");
    click("authoring-generate");

    assertThat(getCurrentView()).isInstanceOf(AuthoringView.class);
    assertThat($(Badge.class).id("authoring-result").getText()).isEqualTo("Invalid changelog");
    assertThat($(Notification.class).all()).isEmpty();
    assertThat(Files.readString(root.resolve("ddl/db.changelog-master.yaml"))).isEqualTo(EMPTY_MASTER);
    assertThat(root.resolve("ddl/changesets")).isEmptyDirectory();
    assertThat($(TextArea.class).id("authoring-sql").getValue()).isNotEmpty();

    click("authoring-back");
    assertThat(field("authoring-title").getValue()).isEqualTo("Add Orders Table");
  }

  @Test
  void withoutALogicalDatabase_onlyTheMessageShows_andPanelAndButtonsAreHidden() throws IOException {
    openProject(false, false);
    navigate(AuthoringView.class);

    assertThat($(Paragraph.class).id("authoring-no-database").isVisible()).isTrue();
    assertThat($(Paragraph.class).id("authoring-no-database").getText())
        .isEqualTo("Open a project and select a logical database in the top bar to author a changeset.");
    assertThat($(Card.class).withId("authoring-panel").exists()).isFalse();
    assertThat($(Button.class).withId("authoring-next").exists()).isFalse();
    assertThat($(Button.class).withId("authoring-generate").exists()).isFalse();
  }

  @Test
  void onePanel_switchesItsTitleAndContentPerStep() {
    navigate(AuthoringView.class);
    Card panel = $(Card.class).id("authoring-panel");

    assertThat(panel.getTitleAsText()).isEqualTo("Step 1 of 2: Metadata");
    assertThat($(Card.class).all()).hasSize(1);
    assertThat($(VerticalLayout.class).id("authoring-step-metadata").isVisible()).isTrue();
    assertThat($(VerticalLayout.class).withId("authoring-step-sql").exists()).isFalse();
    assertThat($(Paragraph.class).withId("authoring-no-database").exists()).isFalse();

    test(field("authoring-title")).setValue("Add Orders Table");
    test(field("authoring-comment")).setValue("why");
    click("authoring-next");

    assertThat(panel.getTitleAsText()).isEqualTo("Step 2 of 2: SQL");
    assertThat($(VerticalLayout.class).withId("authoring-step-metadata").exists()).isFalse();
    assertThat($(VerticalLayout.class).id("authoring-step-sql").isVisible()).isTrue();
  }

  @Test
  void pageTitleAndTranslations_areResolved() {
    AuthoringView view = navigate(AuthoringView.class);

    assertThat(view.getPageTitle()).isEqualTo("Changeset authoring · liquibase-ui");
    assertThat(view.getElement().getOuterHTML()).doesNotContain("!authoring");
  }

  private void assertRedirected(Class<?> view, String message) {
    assertThat(getCurrentView()).isInstanceOf(view);
    assertThat(test($(Notification.class).last()).getText()).isEqualTo(message);
  }

  private void assertFileNameRejected(String name, String message) {
    test(field("authoring-file-name")).setValue(name);
    click("authoring-next");
    assertThat(field("authoring-file-name").isInvalid()).as(name).isTrue();
    assertThat(field("authoring-file-name").getErrorMessage()).as(name).isEqualTo(message);
    assertThat($(TextArea.class).withId("authoring-sql").exists()).isFalse();
  }

  @SuppressWarnings("unchecked")
  private Select<ChangelogStream> stream() {
    return $(Select.class).id("authoring-stream");
  }

  private TextField field(String id) {
    return $(TextField.class).id(id);
  }

  private void click(String id) {
    test($(Button.class).id(id)).click();
  }

  @Test
  void page_carriesItsDesignWidthClass() {
    navigate(AuthoringView.class);

    assertThat(getCurrentView().getElement().getClassList()).contains("lbui-page", "lbui-page--narrow")
        .doesNotContain("lbui-page--wide");
  }
}
