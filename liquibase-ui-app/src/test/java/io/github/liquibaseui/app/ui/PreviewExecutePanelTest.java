package io.github.liquibaseui.app.ui;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.vaadin.browserless.SpringBrowserlessTest;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.confirmdialog.ConfirmDialog;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Pre;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.textfield.TextArea;
import io.github.liquibaseui.app.TestServerDirectories;
import io.github.liquibaseui.app.bootstrap.LiquibaseUiApplication;
import io.github.liquibaseui.app.service.DirtyTreeConfirmationService;
import io.github.liquibaseui.core.domain.operation.ExecutionResult;
import io.github.liquibaseui.core.domain.operation.OperationId;
import io.github.liquibaseui.core.domain.operation.OperationPlan;
import io.github.liquibaseui.core.domain.operation.OperationType;
import io.github.liquibaseui.core.domain.project.ArtifactId;
import io.github.liquibaseui.core.domain.project.ConnectionEndpoint;
import io.github.liquibaseui.core.domain.project.ConnectionId;
import io.github.liquibaseui.core.domain.project.CredentialId;
import io.github.liquibaseui.core.domain.project.DatabaseConnection;
import io.github.liquibaseui.core.domain.project.EngineType;
import io.github.liquibaseui.core.domain.project.EnvironmentId;
import io.github.liquibaseui.core.domain.project.LogicalDatabaseId;
import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.error.ErrorCode;
import io.github.liquibaseui.core.port.AuditRepository.AuditEvent;
import io.github.liquibaseui.core.port.AuditRepository;
import io.github.liquibaseui.core.port.ClockPort;
import io.github.liquibaseui.core.port.GitStatusPort;
import io.github.liquibaseui.core.port.MigrationEngine;
import io.github.liquibaseui.core.service.ExecutionService;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * AC13 / AC19 on the reusable panel, with the real {@link ExecutionService} over a fake migration
 * engine, audit repository and clock: Execute only after a preview, exact typed name on protected
 * environments, stale plan → typed error, audit actor = logged-in user, dirty-tree confirmation,
 * redacted SQL.
 */
@SpringBootTest(classes = LiquibaseUiApplication.class)
@WithMockUser(username = "ada", roles = "OPERATOR")
class PreviewExecutePanelTest extends SpringBrowserlessTest {

  private static final TestServerDirectories DIRECTORIES = TestServerDirectories.create("lbui-preview-panel");
  private static final Path ROOT = Path.of("/workspace/orders-service");
  private static final Instant T0 = Instant.parse("2026-12-10T09:00:00Z");
  private static final String SQL = """
      -- jdbc:postgresql://orders_app:hunter2@prod-db:5432/orders
      CREATE TABLE orders (id BIGINT);
      -- password=hunter2
      """;

  @MockitoBean
  private GitStatusPort gitStatusPort;

  @MockitoBean
  private MigrationEngine migrationEngine;

  @MockitoBean
  private AuditRepository auditRepository;

  @MockitoBean
  private ClockPort clockPort;

  @Autowired
  private ExecutionService executionService;

  @Autowired
  private DirtyTreeConfirmationService dirtyTreeConfirmationService;

  private final DatabaseConnection prod = connection("orders@prod");
  private final AtomicInteger plansMade = new AtomicInteger();
  private PreviewExecutePanel panel;

  @DynamicPropertySource
  static void serverDirectories(DynamicPropertyRegistry registry) {
    DIRECTORIES.register(registry);
  }

  @BeforeEach
  void attachPanel() {
    when(clockPort.now()).thenReturn(T0);
    givenGit(false, 0);
    when(migrationEngine.execute(any(), anyString())).thenAnswer(invocation -> {
      OperationPlan plan = invocation.getArgument(0);
      return new ExecutionResult(plan.id(), true, "Liquibase update completed", T0.plusSeconds(5));
    });
    panel = new PreviewExecutePanel(new BackgroundTasks((Executor) Runnable::run), executionService,
        dirtyTreeConfirmationService);
    UI.getCurrent().add(panel);
  }

  @Test
  void executeIsDisabledUntilPreview_andPreviewShowsRedactedSqlFingerprintAndExpiry() {
    assertThat(button("preview-run").isEnabled()).as("no target yet").isFalse();
    assertThat(button("preview-execute").isEnabled()).isFalse();

    target(false);
    assertThat(button("preview-run").isEnabled()).isTrue();
    assertThat(button("preview-execute").isEnabled()).as("not previewed").isFalse();
    assertThat($(Anchor.class).withId("preview-download").exists()).isFalse();
    assertThat($(Pre.class).withId("preview-sql").exists()).as("no SQL before a preview").isFalse();
    assertThat($(Div.class).id("preview-sql-placeholder").getText()).isEqualTo("SQL that Liquibase will run (secrets redacted)");

    test(button("preview-run")).click();

    assertThat($(Div.class).withId("preview-sql-placeholder").exists()).as("placeholder hidden after a preview").isFalse();
    String shown = $(Pre.class).id("preview-sql").getText();
    assertThat(shown).contains("CREATE TABLE orders").doesNotContain("hunter2")
        .contains("jdbc:postgresql://***@prod-db").contains("password=***");
    assertThat(panel.shownSql()).isEqualTo(shown);
    String meta = $(Paragraph.class).id("preview-meta").getText();
    assertThat(meta).startsWith("Fingerprint ").contains(" · expires ");
    assertThat(button("preview-execute").isEnabled()).isTrue();
    assertThat(button("preview-copy").getText()).isEqualTo("Copy SQL");
    assertThat(button("preview-copy").isEnabled()).isTrue();
    // Copy SQL and Download SQL share one small secondary look (class on the button, class on the link).
    assertThat(button("preview-copy").getClassNames()).contains("lbui-button--secondary-small");
    assertThat($(Anchor.class).id("preview-download").getClassNames()).contains("lbui-button-link");
    assertThat($(Anchor.class).id("preview-download").getText()).isEqualTo("Download SQL");
    assertThat($(Anchor.class).id("preview-download").isVisible()).isTrue();
    assertThat($(Pre.class).id("preview-sql").getElement().getAttribute("tabindex")).isEqualTo("0");
    assertThat($(Anchor.class).id("preview-download").getHref()).isNotBlank();
  }

  @Test
  void protectedEnvironment_requiresTheExactConnectionName() {
    target(true);
    assertThat($(Pill.class).id("preview-protected").isVisible()).isTrue();
    assertThat($(Pill.class).id("preview-protected").getText()).isEqualTo("Protected environment");
    assertThat($(Pill.class).id("preview-protected").getClassNames()).contains("lbui-pill--error");
    test(button("preview-run")).click();

    assertThat(button("preview-execute").isEnabled()).as("name not typed").isFalse();
    test(confirmation()).setValue("ORDERS@PROD");
    assertThat(button("preview-execute").isEnabled()).as("case differs").isFalse();
    test(confirmation()).setValue("orders@prod ");
    assertThat(button("preview-execute").isEnabled()).as("trailing space").isFalse();
    test(confirmation()).setValue("orders@prod");
    assertThat(button("preview-execute").isEnabled()).isTrue();

    test(button("preview-execute")).click();

    ArgumentCaptor<OperationPlan> executed = ArgumentCaptor.forClass(OperationPlan.class);
    verify(migrationEngine).execute(executed.capture(), anyString());
    assertThat(executed.getValue().previewOpened()).isTrue();
    assertThat(executed.getValue().protectedEnvironment()).isTrue();
  }

  @Test
  void unprotectedEnvironment_hidesBannerAndConfirmation() {
    target(false);

    assertThat($(Pill.class).withId("preview-protected").exists()).isFalse();
    assertThat($(TypedConfirmationField.class).withId("preview-confirmation").exists()).isFalse();
  }

  @Test
  void execute_auditsAsTheLoggedInUser_andShowsTheAuditId() {
    target(false);
    test(button("preview-run")).click();

    test(button("preview-execute")).click();

    ArgumentCaptor<AuditEvent> events = ArgumentCaptor.forClass(AuditEvent.class);
    verify(auditRepository, times(2)).append(events.capture());
    assertThat(events.getAllValues()).extracting(AuditEvent::actor).containsOnly("ada");
    assertThat(events.getAllValues()).extracting(AuditEvent::eventType)
        .containsExactly("OPERATION_STARTED", "OPERATION_SUCCEEDED");
    String operationId = events.getValue().operationId().value().toString();
    assertThat($(Banner.class).id("preview-result").getElement().getTextRecursively()).isEqualTo("Executed. Audit id: " + operationId);
    assertThat($(Banner.class).id("preview-result").kind()).isEqualTo(Banner.Kind.SUCCESS);
    assertThat($(Banner.class).id("preview-result").getElement().getAttribute("data-outcome")).isEqualTo("success");
    assertThat(button("preview-execute").isEnabled()).as("a plan runs once").isFalse();
    assertThat($(Pre.class).withId("preview-sql").exists()).isFalse();
  }

  @Test
  void engineFailure_isAnErrorBannerWithTheAuditId() {
    doAnswer(invocation -> {
      OperationPlan plan = invocation.getArgument(0);
      return new ExecutionResult(plan.id(), false, "boom", T0.plusSeconds(5));
    }).when(migrationEngine).execute(any(), anyString());
    target(false);
    test(button("preview-run")).click();

    test(button("preview-execute")).click();

    Banner banner = $(Banner.class).id("preview-result");
    assertThat(banner.kind()).isEqualTo(Banner.Kind.ERROR);
    assertThat(banner.getElement().getAttribute("data-outcome")).isEqualTo("failure");
    assertThat(banner.getElement().getTextRecursively()).startsWith("Liquibase reported a failure. Audit id: ");
  }

  @Test
  void stalePlan_showsTypedError_andRequiresANewPreview() {
    target(false);
    test(button("preview-run")).click();
    when(clockPort.now()).thenReturn(T0.plus(Duration.ofMinutes(16)));

    test(button("preview-execute")).click();

    assertThat(test($(Notification.class).last()).getText())
        .isEqualTo("The plan no longer matches the database. Preview it again.");
    verify(migrationEngine, never()).execute(any(), anyString());
    verify(auditRepository, never()).append(any());
    assertThat(button("preview-execute").isEnabled()).isFalse();
    assertThat($(Banner.class).id("preview-result").getElement().getTextRecursively())
        .isEqualTo("The execution did not complete. Preview again before retrying.");
    assertThat($(Banner.class).id("preview-result").kind()).isEqualTo(Banner.Kind.ERROR);
    assertThat($(Banner.class).id("preview-result").getElement().getAttribute("data-outcome")).isEqualTo("failure");

    when(clockPort.now()).thenReturn(T0.plus(Duration.ofMinutes(20)));
    test(button("preview-run")).click();
    assertThat(button("preview-execute").isEnabled()).isTrue();
    assertThat(plansMade).hasValue(2);
  }

  @Test
  void dirtyTree_cancelKeepsThePreview_confirmExecutes() {
    givenGit(true, 2);
    target(false);
    test(button("preview-run")).click();

    test(button("preview-execute")).click();
    test($(ConfirmDialog.class).id("dirty-tree-dialog")).cancel();

    verify(migrationEngine, never()).execute(any(), anyString());
    assertThat(button("preview-execute").isEnabled()).isTrue();

    test(button("preview-execute")).click();
    test($(ConfirmDialog.class).last()).confirm();

    verify(migrationEngine).execute(any(), anyString());
    assertThat($(Banner.class).id("preview-result").getElement().getTextRecursively()).startsWith("Executed. Audit id: ");
  }

  @Test
  void overrideRequired_needsAReasonOfAtLeastTwentyCharacters_andAuditsIt() {
    target(false);
    panel.setOverrideReasonRequired(true);
    test(button("preview-run")).click();
    assertThat($(TextArea.class).id("preview-override-reason").isVisible()).isTrue();

    assertThat(button("preview-execute").isEnabled()).isFalse();
    test($(TextArea.class).id("preview-override-reason")).setValue("too short");
    assertThat(button("preview-execute").isEnabled()).isFalse();
    test($(TextArea.class).id("preview-override-reason")).setValue("  Hotfix approved in CAB-1234  ");
    assertThat(button("preview-execute").isEnabled()).isTrue();

    test(button("preview-execute")).click();

    ArgumentCaptor<AuditEvent> events = ArgumentCaptor.forClass(AuditEvent.class);
    verify(auditRepository, times(2)).append(events.capture());
    assertThat(events.getValue().overrideReason()).isEqualTo("Hotfix approved in CAB-1234");
  }

  @Test
  void previewFailure_showsTypedError_andAllowsRetry() {
    target(false);
    panel.setPlanner(() -> {
      throw new CoreException(ErrorCode.VAULT_LOCKED, "vault locked");
    });

    test(button("preview-run")).click();

    assertThat(test($(Notification.class).last()).getText())
        .isEqualTo("The vault is locked. An ADMIN must unlock it first.");
    assertThat(button("preview-execute").isEnabled()).isFalse();
    assertThat(button("preview-run").isEnabled()).isTrue();
  }

  @Test
  void hostCanDisablePreview_andChangingTheTargetClearsThePreview() {
    target(false);
    test(button("preview-run")).click();
    assertThat(button("preview-execute").isEnabled()).isTrue();

    panel.setPreviewAllowed(false);
    assertThat(button("preview-run").isEnabled()).isFalse();
    assertThat(button("preview-execute").isEnabled()).isFalse();

    panel.setPreviewAllowed(true);
    test(button("preview-run")).click();
    target(false);
    assertThat(button("preview-execute").isEnabled()).isFalse();
    assertThat($(Pre.class).withId("preview-sql").exists()).isFalse();
  }

  @Test
  void onPreviewed_receivesThePlan_andCanWithholdApproval() {
    target(false);
    java.util.concurrent.atomic.AtomicReference<OperationPlan> seen = new java.util.concurrent.atomic.AtomicReference<>();
    panel.setOnPreviewed(previewed -> {
      seen.set(previewed);
      panel.setApprovalGranted(false);
    });

    test(button("preview-run")).click();

    assertThat(seen.get()).isNotNull();
    assertThat(seen.get().connectionId()).isEqualTo(prod.id());
    assertThat(button("preview-execute").isEnabled()).as("awaiting approval").isFalse();
    panel.setApprovalGranted(true);
    assertThat(button("preview-execute").isEnabled()).isTrue();
  }

  @Test
  void planForAnotherConnection_isDropped() {
    target(false);
    panel.setPlanner(() -> plan(ConnectionId.random()));

    test(button("preview-run")).click();

    assertThat(button("preview-execute").isEnabled()).isFalse();
    assertThat($(Pre.class).withId("preview-sql").exists()).isFalse();
  }

  // ---- fixtures -------------------------------------------------------------------------------

  private void target(boolean protectedEnvironment) {
    panel.setTarget(ROOT, prod, protectedEnvironment);
    panel.setPlanner(() -> {
      plansMade.incrementAndGet();
      return plan(prod.id());
    });
  }

  private OperationPlan plan(ConnectionId connectionId) {
    return new OperationPlan(OperationId.random(), connectionId, OperationType.DDL_UPDATE, SQL, clockPort.now());
  }

  private void givenGit(boolean dirty, int uncommitted) {
    when(gitStatusPort.status(any(), any()))
        .thenReturn(new GitStatusPort.GitStatus(Optional.of("main"), uncommitted, dirty));
  }

  private Button button(String id) {
    return $(Button.class).id(id);
  }

  private TypedConfirmationField confirmation() {
    return $(TypedConfirmationField.class).id("preview-confirmation");
  }

  private static DatabaseConnection connection(String name) {
    return new DatabaseConnection(ConnectionId.random(), name, EnvironmentId.random(), LogicalDatabaseId.random(),
        EngineType.POSTGRESQL, new ConnectionEndpoint("prod-db", 5432, "orders", null), "orders_app",
        CredentialId.random(), new ArtifactId("sha", "local:file:pg.jar"));
  }
}
