package io.github.liquibaseui.app.view.datafixes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.vaadin.browserless.SpringBrowserlessTest;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.GridTester;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Pre;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.radiobutton.RadioButtonGroup;
import io.github.liquibaseui.app.TestServerDirectories;
import io.github.liquibaseui.app.bootstrap.LiquibaseUiApplication;
import io.github.liquibaseui.app.session.ProjectSession;
import io.github.liquibaseui.app.ui.BackgroundTasks;
import io.github.liquibaseui.app.ui.Banner;
import io.github.liquibaseui.app.ui.Pill;
import io.github.liquibaseui.app.ui.TypedConfirmationField;
import io.github.liquibaseui.app.view.datafixes.DataFixLoader.Row;
import io.github.liquibaseui.core.domain.changelog.ChangesetKey;
import io.github.liquibaseui.core.domain.changelog.ChangesetState;
import io.github.liquibaseui.core.domain.changelog.Checksum;
import io.github.liquibaseui.core.domain.changelog.NormalizedChangeset;
import io.github.liquibaseui.core.domain.operation.ExecutionResult;
import io.github.liquibaseui.core.domain.operation.OperationPlan;
import io.github.liquibaseui.core.domain.operation.OperationType;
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
import io.github.liquibaseui.core.port.AuditRepository.AuditEvent;
import io.github.liquibaseui.core.port.AuditRepository;
import io.github.liquibaseui.core.port.ChangelogInspector;
import io.github.liquibaseui.core.port.DatabaseStateReader.ChangesetStatus;
import io.github.liquibaseui.core.port.DatabaseStateReader;
import io.github.liquibaseui.core.port.GitStatusPort;
import io.github.liquibaseui.core.port.MigrationEngine;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.stream.IntStream;
import java.util.stream.Stream;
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
 * AC15 on Data fixes: zero selection disables Run, the selection count is shown, a selection is the
 * next pending fixes, and Run previews and executes exactly that count on the DML tracking tables.
 */
@SpringBootTest(classes = LiquibaseUiApplication.class)
@Import(DataFixesViewTest.InlineBackgroundTasks.class)
@WithMockUser(username = "olivia", roles = "OPERATOR")
class DataFixesViewTest extends SpringBrowserlessTest {

  private static final TestServerDirectories DIRECTORIES = TestServerDirectories.create("lbui-datafixes");
  private static final Path DDL = Path.of("ddl/changelog.yaml");
  private static final Path DML = Path.of("dml/changelog.yaml");
  private static final String DML_TABLE = "DATABASECHANGELOG_DML";

  @MockitoBean
  private GitStatusPort gitStatusPort;

  @MockitoBean
  private ChangelogInspector changelogInspector;

  @MockitoBean
  private DatabaseStateReader databaseStateReader;

  @MockitoBean
  private MigrationEngine migrationEngine;

  @MockitoBean
  private AuditRepository auditRepository;

  @Autowired
  private ApplicationContext context;

  private final List<NormalizedChangeset> fixes = IntStream.range(0, 4).mapToObj(DataFixesViewTest::fix).toList();
  private Path root;
  private DatabaseConnection dev;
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
  void devAndProduction() throws IOException {
    when(gitStatusPort.status(any(), any())).thenReturn(new GitStatusPort.GitStatus(Optional.of("main"), 0, false));
    when(changelogInspector.inspect(any(), any(), eq(DML))).thenReturn(fixes);
    when(migrationEngine.preview(any())).thenAnswer(invocation -> {
      OperationPlan plan = invocation.getArgument(0);
      return "-- update-count-sql " + plan.eligibleChangesetCount() + " on " + plan.trackingTableName();
    });
    when(migrationEngine.execute(any(), anyString())).thenAnswer(invocation -> {
      OperationPlan plan = invocation.getArgument(0);
      return new ExecutionResult(plan.id(), true, "Liquibase update completed", Instant.now());
    });
    root = Files.createDirectories(DIRECTORIES.workspaceRoot().toRealPath().resolve("orders-service"));
    open(new ChangelogRoots(DDL, DML));
    // fix-0 already ran on dev; fix-1..3 are pending there. Nothing ran on production.
    when(databaseStateReader.status(dev.id(), DML_TABLE)).thenReturn(List.of(
        new ChangesetStatus(fixes.get(0).key(), fixes.get(0).checksum(), ChangesetState.DEPLOYED)));
    when(databaseStateReader.status(prod.id(), DML_TABLE)).thenReturn(List.of());
  }

  @Test
  void zeroSelection_disablesRun_andShowsTheCount() {
    navigate(DataFixesView.class);

    assertThat(test(targets()).getSelected()).isEqualTo(dev);
    assertThat($(Span.class).id("datafixes-note").getText())
        .isEqualTo("No promotion state is consulted · tracked in DATABASECHANGELOG_DML");
    assertThat(states()).containsExactly("applied", "idle", "idle", "idle");
    assertThat($(Span.class).id("datafixes-selection-count").getText()).startsWith("0 of 3 pending data fixes selected.");
    assertThat(button("preview-execute").getText()).isEqualTo("Run 0 changeset(s)");
    assertThat(button("preview-run").isEnabled()).isFalse();
    assertThat(button("preview-execute").isEnabled()).isFalse();
    assertThat(checkbox(0).isEnabled()).as("already applied").isFalse();
    verify(databaseStateReader, never()).status(dev.id());
  }

  @Test
  void selectingAFix_selectsThePendingFixesBeforeIt_andUpdatesTheCountAndLabel() {
    navigate(DataFixesView.class);

    test(checkbox(2)).click();

    assertThat(states()).containsExactly("applied", "selected", "selected", "idle");
    assertThat($(Span.class).id("datafixes-selection-count").getText()).startsWith("2 of 3 pending data fixes selected.");
    assertThat(button("preview-execute").getText()).isEqualTo("Run 2 changeset(s)");
    assertThat(button("preview-run").isEnabled()).isTrue();
    assertThat(button("preview-execute").isEnabled()).as("not previewed").isFalse();

    test(checkbox(1)).click();

    assertThat(states()).containsExactly("applied", "idle", "idle", "idle");
    assertThat(button("preview-run").isEnabled()).isFalse();
  }

  @Test
  void run_previewsAndExecutesExactlyTheSelectedCount_onDmlTables_auditedAsTheOperator() {
    navigate(DataFixesView.class);
    test(checkbox(2)).click();

    test(button("preview-run")).click();
    assertThat($(Pre.class).id("preview-sql").getText()).isEqualTo("-- update-count-sql 2 on DATABASECHANGELOG_DML");
    test(button("preview-execute")).click();

    ArgumentCaptor<OperationPlan> executed = ArgumentCaptor.forClass(OperationPlan.class);
    verify(migrationEngine).execute(executed.capture(), anyString());
    assertThat(executed.getValue().type()).isEqualTo(OperationType.DML_UPDATE);
    assertThat(executed.getValue().eligibleChangesetCount()).isEqualTo(2);
    assertThat(executed.getValue().trackingTableName()).isEqualTo(DML_TABLE);
    assertThat(executed.getValue().connectionId()).isEqualTo(dev.id());
    ArgumentCaptor<AuditEvent> events = ArgumentCaptor.forClass(AuditEvent.class);
    verify(auditRepository, times(2)).append(events.capture());
    assertThat(events.getAllValues()).extracting(AuditEvent::actor).containsOnly("olivia");
    assertThat(test($(Notification.class).last()).getText()).startsWith("Executed. Audit id: ");
    assertThat($(Span.class).id("datafixes-selection-count").getText()).as("reloaded, selection cleared")
        .startsWith("0 of 3");
  }

  @Test
  void changingTheSelectionAfterPreview_requiresANewPreview() {
    navigate(DataFixesView.class);
    test(checkbox(1)).click();
    test(button("preview-run")).click();
    assertThat(button("preview-execute").isEnabled()).isTrue();

    test(checkbox(3)).click();

    assertThat(button("preview-execute").isEnabled()).isFalse();
    assertThat($(Pre.class).withId("preview-sql").exists()).isFalse();
  }

  @Test
  void protectedTarget_showsTheBanner_andAnUnprotectedOneDoesNot() {
    navigate(DataFixesView.class);
    assertThat($(Banner.class).withId("datafixes-protected-banner").exists()).isFalse();

    test(targets()).selectItem("orders@prod");

    assertThat($(Banner.class).withId("datafixes-protected-banner").exists()).isTrue();
  }

  @Test
  void protectedTarget_requiresTheTypedConnectionName() {
    navigate(DataFixesView.class);
    test(targets()).selectItem("orders@prod");

    assertThat(states()).containsExactly("idle", "idle", "idle", "idle");
    assertThat($(Pill.class).id("preview-protected").isVisible()).isTrue();
    test(checkbox(0)).click();
    test(button("preview-run")).click();
    assertThat(button("preview-execute").isEnabled()).isFalse();

    test($(TypedConfirmationField.class).id("preview-confirmation")).setValue("orders@prod");

    assertThat(button("preview-execute").isEnabled()).isTrue();
    assertThat(context.getBean(ProjectSession.class).selectedConnection()).contains(prod);
  }

  @Test
  void logicalDatabaseWithoutDmlChangelog_showsTheEmptyState() {
    open(new ChangelogRoots(DDL, null));

    navigate(DataFixesView.class);

    assertThat($(Paragraph.class).id("datafixes-empty").getText()).startsWith("This logical database has no DML changelog.");
    assertThat($(Button.class).withId("preview-run").exists()).isFalse();
  }

  @Test
  void pageTitleAndTranslations() {
    DataFixesView view = navigate(DataFixesView.class);

    assertThat(view.getPageTitle()).isEqualTo("Data fixes · liquibase-ui");
    assertThat(view.getElement().getOuterHTML()).doesNotContain("!datafixes").doesNotContain("!preview");
  }

  // ---- fixtures -------------------------------------------------------------------------------

  private void open(ChangelogRoots changelogs) {
    Environment devEnvironment = new Environment(EnvironmentId.random(), "dev", new EnvironmentRank(1), false);
    Environment prodEnvironment = new Environment(EnvironmentId.random(), "production", new EnvironmentRank(2), true);
    LogicalDatabase orders = new LogicalDatabase(LogicalDatabaseId.random(), "orders", changelogs);
    dev = connection("orders@dev", devEnvironment, orders);
    prod = connection("orders@prod", prodEnvironment, orders);
    Project project = new Project(ProjectId.random(), "orders-service", 1, root,
        List.of(prodEnvironment, devEnvironment), List.of(orders), List.of(prod, dev));
    context.getBean(ProjectSession.class).open(project, root);
  }

  @SuppressWarnings("unchecked")
  private RadioButtonGroup<DatabaseConnection> targets() {
    return (RadioButtonGroup<DatabaseConnection>) $(RadioButtonGroup.class).id("datafixes-target");
  }

  private Button button(String id) {
    return $(Button.class).id(id);
  }

  @SuppressWarnings("unchecked")
  private GridTester<Grid<Row>, Row> grid() {
    return test((Grid<Row>) $(Grid.class).id("datafixes-grid"));
  }

  private List<String> states() {
    GridTester<Grid<Row>, Row> grid = grid();
    return IntStream.range(0, grid.size())
        .mapToObj(row -> grid.getCellComponent(row, DataFixList.ROW_COLUMN).getElement().getAttribute("data-state"))
        .toList();
  }

  private Checkbox checkbox(int row) {
    return descendants(grid().getCellComponent(row, DataFixList.ROW_COLUMN))
        .filter(Checkbox.class::isInstance).map(Checkbox.class::cast).findFirst().orElseThrow();
  }

  private static Stream<Component> descendants(Component component) {
    return Stream.concat(Stream.of(component), component.getChildren().flatMap(DataFixesViewTest::descendants));
  }

  private static NormalizedChangeset fix(int index) {
    return new NormalizedChangeset(index, new ChangesetKey(DML, "p.mehta", "fix-" + index),
        new Checksum("LIQUIBASE", "9:fix-" + index), Set.of(), Set.of(), false, "sql", false);
  }

  private static DatabaseConnection connection(String name, Environment environment, LogicalDatabase database) {
    return new DatabaseConnection(ConnectionId.random(), name, environment.id(), database.id(), EngineType.POSTGRESQL,
        new ConnectionEndpoint(environment.name() + "-db", 5432, "orders", null), "orders_app", CredentialId.random(),
        new ArtifactId("sha", "local:file:pg.jar"));
  }

  @Test
  void list_isHeadless_withACheckboxFirstAndTheChipLast_andTheCaptionIsSentenceCase() {
    navigate(DataFixesView.class);

    assertThat($(Grid.class).id("datafixes-grid").getClassNames()).contains("lbui-table--headless");
    com.vaadin.flow.component.Component cell = grid().getCellComponent(0, DataFixList.ROW_COLUMN);
    assertThat(cell.getElement().getClassList()).contains("lbui-fix-row");
    assertThat(cell.getChildren().map(child -> child.getClass().getSimpleName()).toList())
        .containsExactly("Checkbox", "Div", "StatusChip");
    assertThat($(Span.class).all()).anyMatch(span -> span.hasClassName("lbui-caption")
        && span.getText().equals("Target connection"));
  }

  @Test
  void page_carriesItsDesignWidthClass() {
    navigate(DataFixesView.class);

    assertThat(getCurrentView().getElement().getClassList()).contains("lbui-page", "lbui-page--narrow")
        .doesNotContain("lbui-page--wide");
  }
}
