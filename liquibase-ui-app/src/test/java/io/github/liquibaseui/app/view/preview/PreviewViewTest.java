package io.github.liquibaseui.app.view.preview;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.vaadin.browserless.SpringBrowserlessTest;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Pre;
import com.vaadin.flow.component.radiobutton.RadioButtonGroup;
import io.github.liquibaseui.app.TestServerDirectories;
import io.github.liquibaseui.app.bootstrap.LiquibaseUiApplication;
import io.github.liquibaseui.app.session.ProjectSession;
import io.github.liquibaseui.app.ui.BackgroundTasks;
import io.github.liquibaseui.app.ui.Banner;
import io.github.liquibaseui.app.ui.Pill;
import io.github.liquibaseui.app.ui.TypedConfirmationField;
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
import io.github.liquibaseui.core.port.GitStatusPort;
import io.github.liquibaseui.core.port.MigrationEngine;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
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
 * Preview &amp; Execute route (FR-V7-10, AC13): connections of the selected logical database, DDL and
 * DML previews through {@code OperationPlanner}, the protected-environment confirmation, and an
 * OPERATOR executing with the audit entry recording their username.
 */
@SpringBootTest(classes = LiquibaseUiApplication.class)
@Import(PreviewViewTest.InlineBackgroundTasks.class)
@WithMockUser(username = "olivia", roles = "OPERATOR")
class PreviewViewTest extends SpringBrowserlessTest {

  private static final TestServerDirectories DIRECTORIES = TestServerDirectories.create("lbui-preview");
  private static final ChangelogRoots ROOTS =
      new ChangelogRoots(Path.of("ddl/changelog.yaml"), Path.of("dml/changelog.yaml"));

  @MockitoBean
  private GitStatusPort gitStatusPort;

  @MockitoBean
  private MigrationEngine migrationEngine;

  @MockitoBean
  private AuditRepository auditRepository;

  @Autowired
  private ApplicationContext context;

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
  void projectWithDevAndProd() throws IOException {
    when(gitStatusPort.status(any(), any())).thenReturn(new GitStatusPort.GitStatus(Optional.of("main"), 0, false));
    when(migrationEngine.preview(any())).thenAnswer(invocation -> {
      OperationPlan plan = invocation.getArgument(0);
      return "-- " + plan.type() + " on " + plan.trackingTableName() + "\nCREATE TABLE orders (id BIGINT);";
    });
    when(migrationEngine.execute(any(), anyString())).thenAnswer(invocation -> {
      OperationPlan plan = invocation.getArgument(0);
      return new ExecutionResult(plan.id(), true, "Liquibase update completed", Instant.now());
    });
    root = Files.createDirectories(DIRECTORIES.workspaceRoot().toRealPath().resolve("orders-service"));
    open(ROOTS, true);
  }

  @Test
  void listsTheLogicalDatabasesConnections_withEnvironment_andBothOperations() {
    navigate(PreviewView.class);

    RadioButtonGroup<DatabaseConnection> connections = connectionSelect();
    assertThat(connections.getListDataView().getItems()).containsExactly(dev, prod);
    assertThat(connections.getValue()).isEqualTo(dev);
    assertThat(operationSelect().getListDataView().getItems())
        .containsExactly(OperationType.DDL_UPDATE, OperationType.DML_UPDATE);
    assertThat($(Button.class).id("preview-execute").isEnabled()).isFalse();
  }

  @Test
  void ddlPreview_thenExecute_auditsTheOperator() {
    navigate(PreviewView.class);

    test($(Button.class).id("preview-run")).click();

    assertThat($(Pre.class).id("preview-sql").getText()).startsWith("-- DDL_UPDATE on DATABASECHANGELOG\n");
    test($(Button.class).id("preview-execute")).click();

    ArgumentCaptor<AuditEvent> events = ArgumentCaptor.forClass(AuditEvent.class);
    verify(auditRepository, org.mockito.Mockito.times(2)).append(events.capture());
    assertThat(events.getAllValues()).extracting(AuditEvent::actor).containsOnly("olivia");
    assertThat(events.getValue().connectionId()).isEqualTo(dev.id());
    assertThat($(Banner.class).id("preview-result").getElement().getTextRecursively()).startsWith("Executed. Audit id: ");
  }

  @Test
  void dmlPreview_usesTheDmlTrackingTables() {
    navigate(PreviewView.class);
    operationSelect().setValue(OperationType.DML_UPDATE);

    test($(Button.class).id("preview-run")).click();

    assertThat($(Pre.class).id("preview-sql").getText()).startsWith("-- DML_UPDATE on DATABASECHANGELOG_DML\n");
    test($(Button.class).id("preview-execute")).click();
    ArgumentCaptor<OperationPlan> executed = ArgumentCaptor.forClass(OperationPlan.class);
    verify(migrationEngine).execute(executed.capture(), anyString());
    assertThat(executed.getValue().type()).isEqualTo(OperationType.DML_UPDATE);
    assertThat(executed.getValue().previewSql()).startsWith("-- DML_UPDATE on DATABASECHANGELOG_DML");
  }

  @Test
  void protectedConnection_requiresTypedName_andBecomesTheSessionSelection() {
    navigate(PreviewView.class);
    connectionSelect().setValue(prod);

    assertThat($(Pill.class).id("preview-protected").isVisible()).isTrue();
    assertThat(context.getBean(ProjectSession.class).selectedConnection()).contains(prod);
    test($(Button.class).id("preview-run")).click();
    assertThat($(Button.class).id("preview-execute").isEnabled()).isFalse();

    test($(TypedConfirmationField.class).id("preview-confirmation")).setValue("orders@prod");

    assertThat($(Button.class).id("preview-execute").isEnabled()).isTrue();
  }

  @Test
  void withoutDmlChangelog_offersOnlyDdl() {
    open(new ChangelogRoots(ROOTS.ddlRoot(), null), true);

    navigate(PreviewView.class);

    assertThat(operationSelect().getListDataView().getItems()).containsExactly(OperationType.DDL_UPDATE);
  }

  @Test
  void logicalDatabaseWithoutConnections_showsTheEmptyState() {
    open(ROOTS, false);

    navigate(PreviewView.class);

    assertThat($(Paragraph.class).id("preview-empty").getText()).startsWith("The selected logical database has no connections.");
    assertThat($(Button.class).withId("preview-run").exists()).isFalse();
  }

  @Test
  @WithMockUser(username = "ada", roles = "ADMIN")
  void pageTitleAndTranslations() {
    PreviewView view = navigate(PreviewView.class);

    assertThat(view.getPageTitle()).isEqualTo("Preview & Execute · liquibase-ui");
    assertThat(view.getElement().getOuterHTML()).doesNotContain("!preview");
  }

  // ---- fixtures -------------------------------------------------------------------------------

  private void open(ChangelogRoots changelogs, boolean withConnections) {
    Environment devEnvironment = new Environment(EnvironmentId.random(), "dev", new EnvironmentRank(1), false);
    Environment prodEnvironment = new Environment(EnvironmentId.random(), "production", new EnvironmentRank(2), true);
    LogicalDatabase orders = new LogicalDatabase(LogicalDatabaseId.random(), "orders", changelogs);
    dev = connection("orders@dev", devEnvironment, orders);
    prod = connection("orders@prod", prodEnvironment, orders);
    Project project = new Project(ProjectId.random(), "orders-service", 1, root,
        List.of(devEnvironment, prodEnvironment), List.of(orders), withConnections ? List.of(dev, prod) : List.of());
    context.getBean(ProjectSession.class).open(project, root);
  }

  private static DatabaseConnection connection(String name, Environment environment, LogicalDatabase database) {
    return new DatabaseConnection(ConnectionId.random(), name, environment.id(), database.id(), EngineType.POSTGRESQL,
        new ConnectionEndpoint(environment.name() + "-db", 5432, "orders", null), "orders_app", CredentialId.random(),
        new ArtifactId("sha", "local:file:pg.jar"));
  }

  @SuppressWarnings("unchecked")
  private RadioButtonGroup<DatabaseConnection> connectionSelect() {
    return (RadioButtonGroup<DatabaseConnection>) $(RadioButtonGroup.class).id("preview-connection");
  }

  @SuppressWarnings("unchecked")
  private RadioButtonGroup<OperationType> operationSelect() {
    return (RadioButtonGroup<OperationType>) $(RadioButtonGroup.class).id("preview-operation");
  }

  @Test
  void selectors_areLabelledGroupsInAPlainRow_notInsideAPanel() {
    navigate(PreviewView.class);

    com.vaadin.flow.component.Component connectionGroup = $(RadioButtonGroup.class).id("preview-connection").getParent().orElseThrow();
    com.vaadin.flow.component.Component operationGroup = $(RadioButtonGroup.class).id("preview-operation").getParent().orElseThrow();
    assertThat(connectionGroup.getElement().getClassList()).contains("lbui-labelled");
    assertThat(connectionGroup.getElement().getTextRecursively()).contains("Connection");
    assertThat(operationGroup.getElement().getTextRecursively()).contains("Operation");
    assertThat(connectionGroup.getParent().orElseThrow()).isSameAs(operationGroup.getParent().orElseThrow());
    assertThat(connectionGroup.getParent().orElseThrow().getElement().getClassList())
        .contains("lbui-target-bar", "lbui-target-bar--bottom");
    assertThat(connectionGroup.findAncestor(com.vaadin.flow.component.card.Card.class)).isNull();
  }

  @Test
  void page_carriesItsDesignWidthClass() {
    navigate(PreviewView.class);

    assertThat(getCurrentView().getElement().getClassList()).contains("lbui-page", "lbui-page--narrow")
        .doesNotContain("lbui-page--wide");
  }
}
