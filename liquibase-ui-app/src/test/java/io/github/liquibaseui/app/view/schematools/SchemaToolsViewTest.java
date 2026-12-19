package io.github.liquibaseui.app.view.schematools;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.vaadin.browserless.SpringBrowserlessTest;
import com.vaadin.flow.component.badge.Badge;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Pre;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.textfield.PasswordField;
import com.vaadin.flow.component.textfield.TextField;
import io.github.liquibaseui.app.TestServerDirectories;
import io.github.liquibaseui.app.bootstrap.LiquibaseUiApplication;
import io.github.liquibaseui.app.session.ProjectSession;
import io.github.liquibaseui.app.ui.BackgroundTasks;
import io.github.liquibaseui.core.domain.project.ArtifactId;
import io.github.liquibaseui.core.domain.project.ChangelogRoots;
import io.github.liquibaseui.core.domain.project.ConnectionEndpoint;
import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.core.domain.project.CredentialId;
import io.github.liquibaseui.core.domain.project.DatabaseConnection;
import io.github.liquibaseui.core.domain.project.EngineType;
import io.github.liquibaseui.core.domain.project.Environment;
import io.github.liquibaseui.core.domain.project.EnvironmentId;
import io.github.liquibaseui.core.domain.project.EnvironmentRank;
import io.github.liquibaseui.core.domain.project.LogicalDatabase;
import io.github.liquibaseui.core.domain.project.LogicalDatabaseId;
import io.github.liquibaseui.core.domain.project.Project;
import io.github.liquibaseui.core.domain.project.ProjectId;
import io.github.liquibaseui.core.port.GitStatusPort;
import io.github.liquibaseui.core.port.SchemaToolsPort;
import io.github.liquibaseui.core.port.SchemaToolsPort.GenerateChangelogRequest;
import io.github.liquibaseui.core.port.SchemaToolsPort.GenerateChangelogResult;
import io.github.liquibaseui.core.port.SchemaToolsPort.SchemaDiffRequest;
import io.github.liquibaseui.core.port.SchemaToolsPort.SchemaDiffResult;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Executor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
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
 * AC20 on Schema tools: diff and generate-changelog use connections of the open project (no typed
 * credentials); generating is planned first, stays inside the project root (also against symlinks)
 * and replaces an existing file only when confirmed.
 */
@SpringBootTest(classes = LiquibaseUiApplication.class)
@Import(SchemaToolsViewTest.InlineBackgroundTasks.class)
@WithMockUser(username = "olivia", roles = "OPERATOR")
class SchemaToolsViewTest extends SpringBrowserlessTest {

  private static final TestServerDirectories DIRECTORIES = TestServerDirectories.create("lbui-schema-tools");
  private static final String OUTSIDE_ROOT = "The path is outside the allowed folder (the workspace or project root).";

  @MockitoBean
  private GitStatusPort gitStatusPort;

  @MockitoBean
  private SchemaToolsPort schemaToolsPort;

  @Autowired
  private ApplicationContext context;

  private Path root;
  private DatabaseConnection staging;
  private DatabaseConnection prod;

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
  void projectWithTwoConnections() throws IOException {
    when(gitStatusPort.status(any(), any())).thenReturn(new GitStatusPort.GitStatus(Optional.of("main"), 0, false));
    Path workspace = DIRECTORIES.workspaceRoot().toRealPath();
    root = Files.createDirectories(workspace.resolve("orders-service-" + System.nanoTime()));
    open(true);
    when(schemaToolsPort.generateChangelog(any()))
        .thenAnswer(invocation -> new GenerateChangelogResult(invocation.<GenerateChangelogRequest>getArgument(0).outputPath(), "ok"));
  }

  @Test
  void diff_comparesTwoDifferentProjectConnections_andShowsTheReport() {
    when(schemaToolsPort.diff(any())).thenReturn(new SchemaDiffResult(true, "Differences detected",
        List.of("Missing Table(s):", "orders")));
    navigate(SchemaToolsView.class);
    Button compare = $(Button.class).id("schema-diff-run");
    assertThat(compare.isEnabled()).isFalse();

    select("schema-diff-reference", "orders@staging");
    select("schema-diff-target", "orders@staging");
    assertThat(compare.isEnabled()).as("same connection").isFalse();
    select("schema-diff-target", "orders@prod");
    test(compare).click();

    ArgumentCaptor<SchemaDiffRequest> request = ArgumentCaptor.forClass(SchemaDiffRequest.class);
    verify(schemaToolsPort).diff(request.capture());
    assertThat(request.getValue().referenceConnectionId()).isEqualTo(staging.id());
    assertThat(request.getValue().targetConnectionId()).isEqualTo(prod.id());
    assertThat($(Badge.class).id("schema-diff-outcome").getElement().getAttribute("data-outcome")).isEqualTo("differences");
    assertThat($(Pre.class).id("schema-diff-report").getText()).isEqualTo("Missing Table(s):\norders");
  }

  @Test
  void helperTextSitsAboveTheInput_soEachRowSharesOneBottomEdge() {
    navigate(SchemaToolsView.class);

    assertThat($(TextField.class).id("schema-diff-schema").getThemeNames()).contains("helper-above-field");
    assertThat($(TextField.class).id("schema-generate-output").getThemeNames()).contains("helper-above-field");
  }

  @Test
  void generate_isPlannedFirst_thenWritesInsideTheProjectRoot() {
    navigate(SchemaToolsView.class);
    Button generate = $(Button.class).id("schema-generate-run");
    select("schema-generate-source", "orders@prod");
    assertThat(generate.isEnabled()).as("not planned").isFalse();

    test($(Button.class).id("schema-generate-plan")).click();

    assertThat($(Paragraph.class).id("schema-generate-plan-text").getText())
        .isEqualTo("Writes db/generated/changelog.yaml in the project from the current schema of orders@prod.");
    assertThat($(Checkbox.class).withId("schema-generate-overwrite").exists()).as("new file").isFalse();
    assertThat(generate.isEnabled()).isTrue();
    test(generate).click();

    ArgumentCaptor<GenerateChangelogRequest> request = ArgumentCaptor.forClass(GenerateChangelogRequest.class);
    verify(schemaToolsPort).generateChangelog(request.capture());
    assertThat(request.getValue().outputPath()).isEqualTo(root.resolve("db/generated/changelog.yaml"));
    assertThat(request.getValue().sourceConnectionId()).isEqualTo(prod.id());
    assertThat(test($(Notification.class).last()).getText()).isEqualTo("Changelog written to db/generated/changelog.yaml.");
    assertThat(generate.isEnabled()).as("plan used up").isFalse();
  }

  @Test
  void outputOutsideTheProjectRoot_isRejected_andNothingIsGenerated() throws IOException {
    navigate(SchemaToolsView.class);
    select("schema-generate-source", "orders@prod");

    test($(TextField.class).id("schema-generate-output")).setValue("../elsewhere/changelog.yaml");
    test($(Button.class).id("schema-generate-plan")).click();

    assertThat(test($(Notification.class).last()).getText()).isEqualTo(OUTSIDE_ROOT);
    assertThat($(Button.class).id("schema-generate-run").isEnabled()).isFalse();

    Path outside = Files.createDirectories(root.getParent().resolve("outside-" + System.nanoTime()));
    Files.createSymbolicLink(root.resolve("escape"), outside);
    test($(TextField.class).id("schema-generate-output")).setValue("escape/changelog.yaml");
    test($(Button.class).id("schema-generate-plan")).click();

    assertThat(test($(Notification.class).last()).getText()).isEqualTo(OUTSIDE_ROOT);
    assertThat($(Button.class).id("schema-generate-run").isEnabled()).isFalse();
    verify(schemaToolsPort, never()).generateChangelog(any());
  }

  @Test
  void existingFile_needsTheOverwriteBox_andChangingTheInputDropsThePlan() throws IOException {
    Files.createDirectories(root.resolve("db"));
    Files.writeString(root.resolve("db/changelog.yaml"), "databaseChangeLog: []");
    navigate(SchemaToolsView.class);
    select("schema-generate-source", "orders@prod");
    test($(TextField.class).id("schema-generate-output")).setValue("db/changelog.yaml");
    test($(Button.class).id("schema-generate-plan")).click();

    Checkbox overwrite = $(Checkbox.class).id("schema-generate-overwrite");
    Button generate = $(Button.class).id("schema-generate-run");
    assertThat(overwrite.isVisible()).isTrue();
    assertThat(overwrite.getLabel()).isEqualTo("Replace the existing file db/changelog.yaml");
    assertThat(generate.isEnabled()).isFalse();

    test(overwrite).click();
    assertThat(generate.isEnabled()).isTrue();
    test($(TextField.class).id("schema-generate-output")).setValue("db/other.yaml");
    assertThat(generate.isEnabled()).as("input changed").isFalse();
    assertThat($(Paragraph.class).withId("schema-generate-plan-text").exists()).isFalse();
    verify(schemaToolsPort, never()).generateChangelog(any());
  }

  @Test
  void projectWithoutConnections_showsTheEmptyState() {
    open(false);

    navigate(SchemaToolsView.class);

    assertThat($(Paragraph.class).id("schema-tools-empty").getText()).startsWith("This project has no database connections");
    assertThat($(Button.class).withId("schema-diff-run").exists()).isFalse();
  }

  @Test
  void pageTitleAndTranslations_andNoCredentialFields() {
    SchemaToolsView view = navigate(SchemaToolsView.class);

    assertThat(view.getPageTitle()).isEqualTo("Schema tools · liquibase-ui");
    assertThat(view.getElement().getOuterHTML()).doesNotContain("!schema").doesNotContain("!error");
    assertThat($(PasswordField.class).all()).isEmpty();
  }

  // ---- fixtures -------------------------------------------------------------------------------

  private void open(boolean withConnections) {
    Environment stagingEnvironment = new Environment(EnvironmentId.random(), "staging", new EnvironmentRank(1), false);
    Environment prodEnvironment = new Environment(EnvironmentId.random(), "production", new EnvironmentRank(2), true);
    LogicalDatabase orders = new LogicalDatabase(LogicalDatabaseId.random(), "orders",
        new ChangelogRoots(Path.of("ddl/changelog.yaml"), null));
    staging = connection("orders@staging", stagingEnvironment, orders);
    prod = connection("orders@prod", prodEnvironment, orders);
    Project project = new Project(ProjectId.random(), "orders-service", 1, root,
        List.of(prodEnvironment, stagingEnvironment), List.of(orders),
        withConnections ? List.of(prod, staging) : List.of());
    context.getBean(ProjectSession.class).open(project, root);
  }

  @SuppressWarnings("unchecked")
  private void select(String id, String label) {
    test((ComboBox<DatabaseConnection>) $(ComboBox.class).id(id)).selectItem(label);
  }

  private static DatabaseConnection connection(String name, Environment environment, LogicalDatabase database) {
    return new DatabaseConnection(ConnectionId.random(), name, environment.id(), database.id(), EngineType.POSTGRESQL,
        new ConnectionEndpoint(environment.name() + "-db", 5432, "orders", null), "orders_app", CredentialId.random(),
        new ArtifactId("sha", "local:file:pg.jar"));
  }

  @Test
  void page_carriesItsDesignWidthClass() {
    navigate(SchemaToolsView.class);

    assertThat(getCurrentView().getElement().getClassList()).contains("lbui-page", "lbui-page--narrow")
        .doesNotContain("lbui-page--wide");
  }
}
