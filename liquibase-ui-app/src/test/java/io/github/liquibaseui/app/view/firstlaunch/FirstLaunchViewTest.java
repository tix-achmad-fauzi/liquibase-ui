package io.github.liquibaseui.app.view.firstlaunch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.vaadin.browserless.SpringBrowserlessTest;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.card.Card;
import com.vaadin.flow.component.confirmdialog.ConfirmDialog;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.internal.PendingJavaScriptInvocation;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.provider.hierarchy.HierarchicalQuery;
import io.github.liquibaseui.app.TestServerDirectories;
import io.github.liquibaseui.app.bootstrap.LiquibaseUiApplication;
import io.github.liquibaseui.app.session.ProjectSession;
import io.github.liquibaseui.app.ui.BackgroundTasks;
import io.github.liquibaseui.app.ui.WorkspaceFolderPicker;
import io.github.liquibaseui.app.view.overview.OverviewView;
import io.github.liquibaseui.core.domain.project.ChangelogFormat;
import io.github.liquibaseui.core.domain.project.LogicalDatabase;
import io.github.liquibaseui.core.domain.project.Project;
import io.github.liquibaseui.core.domain.project.ProjectScaffold;
import io.github.liquibaseui.core.port.GitStatusPort;
import io.github.liquibaseui.core.service.ProjectService;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Executor;
import java.util.stream.Stream;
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
import tools.jackson.databind.node.JsonNodeFactory;

/** FR-V7-07 / AC9: open or initialize projects inside the workspace root only; import reporting. */
@SpringBootTest(classes = LiquibaseUiApplication.class)
@Import(FirstLaunchViewTest.InlineBackgroundTasks.class)
class FirstLaunchViewTest extends SpringBrowserlessTest {

  private static final TestServerDirectories DIRECTORIES = TestServerDirectories.create("lbui-first-launch");

  @MockitoBean
  private GitStatusPort gitStatusPort;

  @Autowired
  private ApplicationContext context;

  @Autowired
  private ProjectService projectService;

  private Path workspace;
  private Path outside;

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

  @BeforeEach
  void freshWorkspace() throws IOException {
    when(gitStatusPort.status(any(), any())).thenReturn(new GitStatusPort.GitStatus(Optional.of("main"), 0, false));
    workspace = DIRECTORIES.workspaceRoot().toRealPath();
    clear(workspace);
    Files.deleteIfExists(DIRECTORIES.dataDir().resolve("recent-projects.txt"));
    outside = Files.createDirectories(DIRECTORIES.dataDir().resolve("outside")).toRealPath();
  }

  @Test
  @WithMockUser(username = "olivia", roles = "OPERATOR")
  void openProject_putsItInTheSessionAndNavigatesToOverview() throws IOException {
    Path orders = Files.createDirectories(workspace.resolve("orders-service"));
    projectService.initialize(orders, "orders-service");
    navigate(FirstLaunchView.class);

    pickFolder("open-project", orders);

    assertThat(getCurrentView()).isInstanceOf(OverviewView.class);
    assertThat(projectSession().root()).contains(orders);
    assertThat(projectSession().project().orElseThrow().name()).isEqualTo("orders-service");
  }

  @Test
  @WithMockUser(username = "olivia", roles = "OPERATOR")
  void folderWithoutDescriptor_offersInitializeThenOpens() throws IOException {
    Path billing = Files.createDirectories(workspace.resolve("billing-service"));
    navigate(FirstLaunchView.class);

    pickFolder("open-project", billing);
    ConfirmDialog dialog = $(ConfirmDialog.class).id("initialize-project-dialog");
    assertThat(test(dialog).getText()).contains("billing-service").doesNotContain(workspace.toString());
    test(dialog).confirm();

    assertThat(billing.resolve("liquibase-ui.yaml")).isRegularFile();
    assertThat(getCurrentView()).isInstanceOf(OverviewView.class);
    assertThat(projectSession().project().orElseThrow().name()).isEqualTo("billing-service");
  }

  @Test
  @WithMockUser(username = "olivia", roles = "OPERATOR")
  void pathOutsideWorkspace_isRejected() throws IOException {
    projectService.initialize(outside, "outside");
    FirstLaunchView view = navigate(FirstLaunchView.class);

    view.open(outside);
    view.open(workspace.resolve("../outside"));

    assertThat(notificationTexts()).containsOnly(
        "The path is outside the allowed folder (the workspace or project root).");
    assertThat(projectSession().isProjectOpen()).isFalse();
    assertThat(getCurrentView()).isInstanceOf(FirstLaunchView.class);
  }

  @Test
  @WithMockUser(username = "olivia", roles = "OPERATOR")
  void picker_listsWorkspaceFoldersOnly_hidingSymlinkEscapes() throws IOException {
    Files.createDirectories(workspace.resolve("orders-service"));
    Files.createDirectories(workspace.resolve(".cache"));
    Files.createSymbolicLink(workspace.resolve("escape"), outside);
    navigate(FirstLaunchView.class);

    test($(Button.class).id("open-project")).click();
    WorkspaceFolderPicker picker = $(WorkspaceFolderPicker.class).first();
    List<Path> topLevel = picker.tree().getDataProvider().fetchChildren(new HierarchicalQuery<>(null, null)).toList();

    assertThat(topLevel).extracting(path -> path.getFileName().toString()).containsExactly("orders-service", ".cache");
    assertThat($(Button.class).id("workspace-folder-select").isEnabled()).as("nothing selected yet").isFalse();
  }

  @Test
  @WithMockUser(username = "ada", roles = "ADMIN")
  void importProperties_reportsSecretAndUnsupportedKeysWithoutImportingSecrets() throws IOException {
    Path legacy = Files.createDirectories(workspace.resolve("legacy-app"));
    Files.writeString(legacy.resolve("liquibase.properties"), """
        url=jdbc:postgresql://db:5432/orders
        username=app
        password=s3cret-value
        changelogFile=db/changelog.yaml
        liquibase.hub.mode=off
        """);
    navigate(FirstLaunchView.class);

    pickFolder("import-properties", legacy);

    Card report = $(Card.class).id("import-report");
    assertThat(report.getElement().getTextRecursively()).doesNotContain("s3cret-value");
    assertThat($(Div.class).id("import-secret-keys").getElement().getTextRecursively())
        .contains("Secret keys skipped (not imported): 1").contains("password");
    assertThat($(Div.class).id("import-unsupported-keys").getElement().getTextRecursively())
        .contains("Unsupported keys ignored: 1").contains("hub");
    assertThat(Files.readString(legacy.resolve("liquibase-ui.yaml"))).doesNotContain("s3cret-value");
    assertThat(projectSession().root()).contains(legacy);

    test($(Button.class).id("import-continue")).click();
    assertThat(getCurrentView()).isInstanceOf(OverviewView.class);
  }

  @Test
  @WithMockUser(username = "ada", roles = "ADMIN")
  void importProperties_whenFileMissing_saysSo() throws IOException {
    Path empty = Files.createDirectories(workspace.resolve("empty-app"));
    navigate(FirstLaunchView.class);

    pickFolder("import-properties", empty);

    assertThat(notificationTexts()).containsExactly("The selected folder has no liquibase.properties file.");
    assertThat(projectSession().isProjectOpen()).isFalse();
  }

  @Test
  @WithMockUser(username = "ada", roles = "ADMIN")
  void importProperties_whenFileLinksOutOfTheProject_isRejected() throws IOException {
    Path linked = Files.createDirectories(workspace.resolve("linked-app"));
    Path foreign = Files.writeString(outside.resolve("liquibase.properties"), "url=jdbc:h2:mem:x\n");
    Files.createSymbolicLink(linked.resolve("liquibase.properties"), foreign);
    navigate(FirstLaunchView.class);

    pickFolder("import-properties", linked);

    assertThat(notificationTexts()).containsExactly(
        "The path is outside the allowed folder (the workspace or project root).");
    assertThat(linked.resolve("liquibase-ui.yaml")).doesNotExist();
  }

  @Test
  @WithMockUser(username = "olivia", roles = "OPERATOR")
  void operator_seesNoImportOrRescan() {
    navigate(FirstLaunchView.class);

    assertThat($(Button.class).withId("open-project").exists()).isTrue();
    assertThat($(Button.class).withId("import-properties").exists()).isFalse();
    assertThat($(Button.class).withId("rescan-drivers").exists()).isFalse();
  }

  @Test
  @WithMockUser(username = "ada", roles = "ADMIN")
  void rescanDrivers_showsResultUnderStepOne() {
    navigate(FirstLaunchView.class);
    assertThat($(Span.class).withId("driver-scan-state").exists()).as("hidden until a rescan").isFalse();

    test($(Button.class).id("rescan-drivers")).click();

    assertThat($(Span.class).id("driver-scan-state").getText())
        .isEqualTo("Driver scan complete: no drivers found in the drivers folder.");
  }

  @Test
  @WithMockUser(username = "olivia", roles = "OPERATOR")
  void recentProjects_showOnlyExistingProjectsInsideTheWorkspace() throws IOException {
    Path orders = Files.createDirectories(workspace.resolve("teams/orders-service"));
    projectService.initialize(orders, "orders-service");
    projectService.initialize(outside, "outside");
    navigate(FirstLaunchView.class);

    assertThat($(Button.class).id("recent-project-0").getText()).isEqualTo("teams/orders-service");
    assertThat($(com.vaadin.flow.component.html.H3.class).all())
        .anyMatch(title -> title.hasClassName("lbui-first-launch-recent-title") && title.getText().equals("Recent projects"));
    assertThat($(Button.class).withId("recent-project-1").exists()).as("outside project filtered").isFalse();

    test($(Button.class).id("recent-project-0")).click();
    assertThat(getCurrentView()).isInstanceOf(OverviewView.class);
  }

  @Test
  @WithMockUser(username = "olivia", roles = "OPERATOR")
  void copy_writesExampleToTheBrowserClipboard() {
    navigate(FirstLaunchView.class);

    test($(Button.class).id("step-1-copy")).click();
    PendingJavaScriptInvocation invocation = UI.getCurrent().getInternals().dumpPendingJavaScriptInvocations().stream()
        .filter(pending -> pending.getInvocation().getExpression().contains("navigator.clipboard.writeText"))
        .findFirst()
        .orElseThrow();
    assertThat(invocation.getInvocation().getParameters()).contains("org.postgresql:postgresql:42.7.3");
    invocation.complete(JsonNodeFactory.instance.nullNode());

    assertThat(notificationTexts()).containsExactly("Copied to the clipboard.");
  }

  @Test
  @WithMockUser(username = "ada", roles = "ADMIN")
  void admin_seesTheNewProjectButton() {
    navigate(FirstLaunchView.class);

    assertThat($(Button.class).withId("new-project").exists()).isTrue();
  }

  @Test
  @WithMockUser(username = "olivia", roles = "OPERATOR")
  void operator_seesNoNewProjectButton_andTheServerRefusesTheAction() {
    FirstLaunchView view = navigate(FirstLaunchView.class);
    assertThat($(Button.class).withId("new-project").exists()).isFalse();

    view.createProject(new NewProjectDialog("olivia", scaffold -> {
    }), new ProjectScaffold("crafted", "main", "olivia", ChangelogFormat.YAML));

    assertThat(notificationTexts()).containsExactly("You do not have permission for this action.");
    assertThat(workspace.resolve("crafted")).doesNotExist();
    assertThat(projectSession().isProjectOpen()).isFalse();
  }

  @Test
  @WithMockUser(username = "ada", roles = "ADMIN")
  void newProject_createsTheTreeOpensItAndGoesToOverview() throws IOException {
    navigate(FirstLaunchView.class);

    test($(Button.class).id("new-project")).click();
    assertThat($(TextField.class).id("new-project-author").getValue()).isEqualTo("ada");
    test($(TextField.class).id("new-project-name")).setValue("demo-project");
    test($(TextField.class).id("new-project-database")).setValue("orders");
    test($(Select.class).id("new-project-format")).selectItem("XML");
    test($(Button.class).id("new-project-create")).click();
    roundTrip();

    Path root = workspace.resolve("demo-project");
    assertThat(root.resolve("liquibase-ui.yaml")).isRegularFile();
    assertThat(root.resolve("ddl/db.changelog-master.xml")).isRegularFile();
    assertThat(root.resolve("dml/db.changelog-master.xml")).isRegularFile();
    assertThat(root.resolve("ddl/changesets/0001-example.xml")).isRegularFile();
    assertThat(root.resolve("dml/changesets/0001-example.xml")).isRegularFile();
    assertThat(Files.readString(root.resolve("ddl/changesets/0001-example.xml")))
        .contains("ddl-0001-example").contains("ada");
    assertThat(Files.readString(root.resolve("dml/changesets/0001-example.xml")))
        .contains("dml-0001-example").contains("ada");
    for (String master : List.of("ddl/db.changelog-master.xml", "dml/db.changelog-master.xml")) {
      String live = Files.readString(root.resolve(master)).replaceAll("(?s)<!--.*?-->", "");
      assertThat(live).as(master + " outside comments").doesNotContain("<changeSet").doesNotContain("<include");
    }

    Project reloaded = projectService.open(root).orElseThrow();
    assertThat(reloaded.name()).isEqualTo("demo-project");
    assertThat(reloaded.environments()).singleElement().satisfies(environment -> {
      assertThat(environment.name()).isEqualTo("dev");
      assertThat(environment.rank().value()).isEqualTo(1);
    });
    LogicalDatabase database = reloaded.logicalDatabases().getFirst();
    assertThat(database.name()).isEqualTo("orders");
    assertThat(database.changelogs().ddlRoot().toString().replace('\\', '/')).endsWith("ddl/db.changelog-master.xml");
    assertThat(database.changelogs().dmlRoot().toString().replace('\\', '/')).endsWith("dml/db.changelog-master.xml");
    assertThat(reloaded.connections()).isEmpty();

    assertThat(getCurrentView()).isInstanceOf(OverviewView.class);
    assertThat(projectSession().root()).contains(root);
    assertThat(projectSession().project().orElseThrow().name()).isEqualTo("demo-project");
  }

  @Test
  @WithMockUser(username = "ada", roles = "ADMIN")
  void newProject_whenTheFolderExists_changesNothingAndKeepsTheDialogOpen() throws IOException {
    Path taken = Files.createDirectories(workspace.resolve("taken"));
    Path marker = Files.writeString(taken.resolve("marker.txt"), "keep me");
    navigate(FirstLaunchView.class);

    test($(Button.class).id("new-project")).click();
    test($(TextField.class).id("new-project-name")).setValue("taken");
    test($(Button.class).id("new-project-create")).click();
    roundTrip();

    assertThat(Files.readString(marker)).isEqualTo("keep me");
    assertThat(taken.resolve("liquibase-ui.yaml")).doesNotExist();
    assertThat(taken.resolve("ddl")).doesNotExist();
    try (Stream<Path> entries = Files.list(workspace)) {
      assertThat(entries.map(path -> path.getFileName().toString())).containsExactly("taken");
    }
    assertThat($(Dialog.class).id("new-project-dialog").isOpened()).isTrue();
    TextField name = $(TextField.class).id("new-project-name");
    assertThat(name.isInvalid()).isTrue();
    assertThat(name.getErrorMessage())
        .isEqualTo("A folder with this name already exists in the workspace. Choose another name.");
    assertThat(projectSession().isProjectOpen()).isFalse();
    assertThat(getCurrentView()).isInstanceOf(FirstLaunchView.class);
  }

  @Test
  @WithMockUser(username = "ada", roles = "ADMIN")
  void newProjectDialog_isTranslated() {
    navigate(FirstLaunchView.class);

    test($(Button.class).id("new-project")).click();

    assertThat($(Dialog.class).id("new-project-dialog").getElement().getTextRecursively())
        .doesNotContain("!firstlaunch");
  }

  @Test
  @WithMockUser(username = "ada", roles = "ADMIN")
  void everyStringIsTranslated() {
    FirstLaunchView view = navigate(FirstLaunchView.class);
    test($(Button.class).id("open-project")).click();

    String rendered = view.getElement().getTextRecursively()
        + $(WorkspaceFolderPicker.class).first().getElement().getOuterHTML();
    assertThat(rendered).doesNotContain("!firstlaunch").doesNotContain("!folderPicker");
    assertThat(view.getPageTitle()).isEqualTo("First launch · liquibase-ui");
  }

  private void pickFolder(String actionButtonId, Path folder) {
    test($(Button.class).id(actionButtonId)).click();
    WorkspaceFolderPicker picker = $(WorkspaceFolderPicker.class).first();
    picker.tree().select(folder);
    test($(Button.class).id("workspace-folder-select")).click();
    roundTrip();
  }

  private List<String> notificationTexts() {
    roundTrip();
    return $(Notification.class).all().stream().map(notification -> test(notification).getText()).toList();
  }

  private ProjectSession projectSession() {
    return context.getBean(ProjectSession.class);
  }

  private static void clear(Path directory) throws IOException {
    try (Stream<Path> entries = Files.walk(directory)) {
      entries.sorted(Comparator.reverseOrder())
          .filter(path -> !path.equals(directory))
          .forEach(path -> {
            try {
              Files.delete(path);
            } catch (IOException exception) {
              throw new UncheckedIOException(exception);
            }
          });
    }
  }
}
