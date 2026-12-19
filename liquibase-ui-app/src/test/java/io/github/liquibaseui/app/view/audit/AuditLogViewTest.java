package io.github.liquibaseui.app.view.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.vaadin.browserless.SpringBrowserlessTest;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.GridTester;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import io.github.liquibaseui.app.TestServerDirectories;
import io.github.liquibaseui.app.bootstrap.LiquibaseUiApplication;
import io.github.liquibaseui.app.presentation.AuditRowView;
import io.github.liquibaseui.app.session.ProjectSession;
import io.github.liquibaseui.app.ui.BackgroundTasks;
import io.github.liquibaseui.core.domain.operation.OperationId;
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
import io.github.liquibaseui.core.port.AuditRepository;
import io.github.liquibaseui.core.port.AuditRepository.AuditEvent;
import io.github.liquibaseui.core.port.GitStatusPort;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Executor;
import java.util.stream.IntStream;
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
 * AC17 on the Audit log: the selected logical database's events are listed newest first with outcome
 * chips and a detail panel, and exported as CSV (formula-injection safe) and JSON, both redacted.
 */
@SpringBootTest(classes = LiquibaseUiApplication.class)
@Import(AuditLogViewTest.InlineBackgroundTasks.class)
@WithMockUser(username = "olivia", roles = "OPERATOR")
class AuditLogViewTest extends SpringBrowserlessTest {

  private static final TestServerDirectories DIRECTORIES = TestServerDirectories.create("lbui-audit");

  @MockitoBean
  private GitStatusPort gitStatusPort;

  @MockitoBean
  private AuditRepository auditRepository;

  @Autowired
  private ApplicationContext context;

  private Path root;
  private DatabaseConnection staging;
  private DatabaseConnection prod;
  private DatabaseConnection billing;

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
  void ordersOnStagingAndProduction() throws IOException {
    when(gitStatusPort.status(any(), any())).thenReturn(new GitStatusPort.GitStatus(Optional.of("main"), 0, false));
    root = Files.createDirectories(DIRECTORIES.workspaceRoot().toRealPath().resolve("orders-service"));
    open(true);
    OperationId run = OperationId.random();
    when(auditRepository.findByConnection(eq(staging.id()), anyInt())).thenReturn(List.of(
        event(run, staging, 1, "OPERATION_FAILED", false, "006-create-shipments failed", "2026-08-28T11:02:00Z"),
        event(run, staging, 0, "OPERATION_STARTED", false, "Operation started", "2026-08-28T11:02:00Z"),
        event(OperationId.random(), staging, 1, "OPERATION_SUCCEEDED", true, "Promoted 004, 005", "2026-08-27T16:41:00Z")));
    when(auditRepository.findByConnection(eq(prod.id()), anyInt())).thenReturn(List.of(
        event(OperationId.random(), prod, 1, "OPERATION_SUCCEEDED", true, "Promoted 001, 002, 003", "2026-08-04T10:05:00Z")));
  }

  @Test
  void listsTheLogicalDatabasesEventsNewestFirst_withNamesFromTheProjectAndOutcomeChips() {
    navigate(AuditLogView.class);

    assertThat(column(AuditTable.MESSAGE_COLUMN))
        .containsExactly("006-create-shipments failed", "Operation started", "Promoted 004, 005", "Promoted 001, 002, 003");
    assertThat(column(AuditTable.CONNECTION_COLUMN))
        .containsExactly("orders@staging", "orders@staging", "orders@staging", "orders@prod");
    assertThat(column(AuditTable.OPERATION_COLUMN)).containsOnly("DDL_PROMOTION");
    assertThat(column(AuditTable.USER_COLUMN)).containsOnly("olivia");
    assertThat(column(AuditTable.TIME_COLUMN)).allSatisfy(time -> assertThat(time).isNotBlank());
    assertThat(outcomes()).containsExactly("FAILED", "STARTED", "SUCCESS", "SUCCESS");
    assertThat($(Span.class).id("audit-summary").getText()).isEqualTo("4 events, newest first. Select a row for details.");
    verify(auditRepository, never()).findByConnection(eq(billing.id()), anyInt());
  }

  @Test
  void clickingARow_opensItsDetailPanel_withRedactedSql() {
    navigate(AuditLogView.class);

    grid().clickRow(2);

    AuditRowView row = grid().getRow(2);
    assertThat(grid().getComponent().isDetailsVisible(row)).isTrue();
    assertThat(grid().getCellComponent(2, AuditTable.CHEVRON_COLUMN).getElement().getAttribute("icon"))
        .as("chevron points down while expanded").isEqualTo("vaadin:angle-down");
    grid().clickRow(2);
    assertThat(grid().getComponent().isDetailsVisible(row)).as("second click collapses").isFalse();
    AuditDetailPanel detail = new AuditDetailPanel(row);
    assertThat(detail.getElement().getTextRecursively())
        .contains("Environment", "staging", "Project", "orders-service", "Success", "password=***")
        .doesNotContain("hunter2")
        .doesNotContain("!audit");
  }

  @Test
  void operationKinds_colorDdlDmlRollbackAndLock() {
    assertThat(AuditTable.kind("DDL_PROMOTION")).isEqualTo("ddl");
    assertThat(AuditTable.kind("UPDATE")).isEqualTo("ddl");
    assertThat(AuditTable.kind("DML_UPDATE")).isEqualTo("dml");
    assertThat(AuditTable.kind("ROLLBACK_TAG")).isEqualTo("rollback");
    assertThat(AuditTable.kind("RELEASE_LOCK")).isEqualTo("lock");
  }

  @Test
  void exports_areRedacted_formulaSafeCsv_andVersionedJson() {
    when(auditRepository.findByConnection(eq(prod.id()), anyInt())).thenReturn(List.of(
        event(OperationId.random(), prod, 1, "OPERATION_FAILED", false,
            "=cmd|' /C calc'!A0 via jdbc:postgresql://admin:s3cret@prod-db:5432/orders", "2026-08-04T10:05:00Z")));
    AuditLogView view = navigate(AuditLogView.class);

    String csv = view.csvExport();
    String json = view.jsonExport();

    assertThat(csv).contains("\"'=cmd|' /C calc'!A0 via jdbc:postgresql://***@prod-db:5432/orders\"");
    assertThat(json).startsWith("{\"schemaVersion\":\"v2\"").contains("\"osUser\":\"olivia\"");
    assertThat(csv + json).doesNotContain("s3cret").doesNotContain("hunter2");
    assertThat($(Anchor.class).id("audit-export-csv").getHref()).isNotBlank();
    assertThat($(Anchor.class).id("audit-export-json").getHref()).isNotBlank();
  }

  @Test
  void moreEventsThanTheWindow_showsOnlyTheLatest_andSaysSo() {
    List<AuditEvent> many = IntStream.range(0, AuditLoader.WINDOW + 1)
        .mapToObj(index -> event(OperationId.random(), prod, 1, "OPERATION_SUCCEEDED", true, "run " + index,
            Instant.parse("2026-01-01T00:00:00Z").plusSeconds(index).toString()))
        .toList();
    when(auditRepository.findByConnection(eq(prod.id()), anyInt())).thenReturn(many);

    navigate(AuditLogView.class);

    assertThat(grid().size()).isEqualTo(AuditLoader.WINDOW);
    assertThat($(Span.class).id("audit-summary").getText()).startsWith("The latest 500 events");
  }

  @Test
  void refresh_readsTheAuditStoreAgain() {
    navigate(AuditLogView.class);
    when(auditRepository.findByConnection(eq(staging.id()), anyInt())).thenReturn(List.of());

    test($(Button.class).id("audit-refresh")).click();

    assertThat(column(AuditTable.MESSAGE_COLUMN)).containsExactly("Promoted 001, 002, 003");
  }

  @Test
  void auditStoreFailure_keepsTheScreenUsable() {
    when(auditRepository.findByConnection(any(), anyInt())).thenThrow(new IllegalStateException("db file locked"));

    navigate(AuditLogView.class);

    assertThat($(Paragraph.class).id("audit-empty").getText()).startsWith("The audit log could not be read.")
        .doesNotContain("db file locked");
    assertThat($(Grid.class).withId("audit-grid").exists()).isFalse();
    assertThat($(Anchor.class).id("audit-export-csv").isEnabled()).isFalse();

    doReturn(List.of()).when(auditRepository).findByConnection(any(), anyInt());
    test($(Button.class).id("audit-refresh")).click();

    assertThat($(Paragraph.class).withId("audit-empty").exists()).isFalse();
    assertThat($(Span.class).id("audit-summary").getText()).isEqualTo("No audit events yet for this logical database.");
  }

  @Test
  void logicalDatabaseWithoutConnections_showsTheEmptyState() {
    open(false);

    navigate(AuditLogView.class);

    assertThat($(Paragraph.class).id("audit-empty").getText())
        .startsWith("The selected logical database has no connections");
    assertThat($(Grid.class).withId("audit-grid").exists()).isFalse();
  }

  @Test
  void pageTitleAndTranslations() {
    AuditLogView view = navigate(AuditLogView.class);

    assertThat(view.getPageTitle()).isEqualTo("Audit log · liquibase-ui");
    assertThat(view.getElement().getOuterHTML()).doesNotContain("!audit").doesNotContain("!error");
  }

  // ---- fixtures -------------------------------------------------------------------------------

  private void open(boolean withConnections) {
    Environment stagingEnvironment = new Environment(EnvironmentId.random(), "staging", new EnvironmentRank(1), false);
    Environment prodEnvironment = new Environment(EnvironmentId.random(), "production", new EnvironmentRank(2), true);
    LogicalDatabase orders = new LogicalDatabase(LogicalDatabaseId.random(), "orders",
        new ChangelogRoots(Path.of("ddl/changelog.yaml"), null));
    LogicalDatabase billingDatabase = new LogicalDatabase(LogicalDatabaseId.random(), "billing",
        new ChangelogRoots(Path.of("billing/changelog.yaml"), null));
    staging = connection("orders@staging", stagingEnvironment, orders);
    prod = connection("orders@prod", prodEnvironment, orders);
    billing = connection("billing@prod", prodEnvironment, billingDatabase);
    Project project = new Project(ProjectId.random(), "orders-service", 1, root,
        List.of(prodEnvironment, stagingEnvironment), List.of(orders, billingDatabase),
        withConnections ? List.of(prod, staging, billing) : List.of(billing));
    context.getBean(ProjectSession.class).open(project, root);
    context.getBean(ProjectSession.class).selectLogicalDatabase(orders.id());
  }

  /** An event as {@code ExecutionService} writes it: connection id only, no stored names. */
  private static AuditEvent event(
      OperationId operation, DatabaseConnection connection, int sequence, String type, boolean success,
      String message, String occurredAt
  ) {
    return new AuditEvent(operation, connection.id(), type, success, message, Instant.parse(occurredAt), "olivia",
        sequence, null, null, null, null, null, null, "DDL_PROMOTION", null,
        "-- password=hunter2\nCREATE TABLE shipments (id INT);", null, null, null, null, null, null, null, null, null);
  }

  @SuppressWarnings("unchecked")
  private GridTester<Grid<AuditRowView>, AuditRowView> grid() {
    return test((Grid<AuditRowView>) $(Grid.class).id("audit-grid"));
  }

  private List<String> column(String key) {
    GridTester<Grid<AuditRowView>, AuditRowView> grid = grid();
    int index = grid.getComponent().getColumns().indexOf(grid.getComponent().getColumnByKey(key));
    return IntStream.range(0, grid.size()).mapToObj(row -> grid.getCellText(row, index)).toList();
  }

  private List<String> outcomes() {
    GridTester<Grid<AuditRowView>, AuditRowView> grid = grid();
    return IntStream.range(0, grid.size())
        .mapToObj(row -> grid.getCellComponent(row, AuditTable.OUTCOME_COLUMN).getElement().getAttribute("data-outcome"))
        .toList();
  }

  private static DatabaseConnection connection(String name, Environment environment, LogicalDatabase database) {
    return new DatabaseConnection(ConnectionId.random(), name, environment.id(), database.id(), EngineType.POSTGRESQL,
        new ConnectionEndpoint(environment.name() + "-db", 5432, "orders", null), "orders_app", CredentialId.random(),
        new ArtifactId("sha", "local:file:pg.jar"));
  }

  @Test
  void page_carriesItsDesignWidthClass() {
    navigate(AuditLogView.class);

    assertThat(getCurrentView().getElement().getClassList()).contains("lbui-page", "lbui-page--wide")
        .doesNotContain("lbui-page--narrow");
  }
}
