package io.github.liquibaseui.app.view.locks;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.vaadin.browserless.SpringBrowserlessTest;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.GridTester;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.notification.Notification;
import io.github.liquibaseui.app.TestServerDirectories;
import io.github.liquibaseui.app.bootstrap.LiquibaseUiApplication;
import io.github.liquibaseui.app.session.ProjectSession;
import io.github.liquibaseui.app.ui.BackgroundTasks;
import io.github.liquibaseui.app.ui.TypedConfirmationField;
import io.github.liquibaseui.app.view.locks.LockLoader.Row;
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
import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.error.ErrorCode;
import io.github.liquibaseui.core.port.AuditRepository;
import io.github.liquibaseui.core.port.AuditRepository.AuditEvent;
import io.github.liquibaseui.core.port.GitStatusPort;
import io.github.liquibaseui.core.service.LockService.LockInfo;
import io.github.liquibaseui.engine.liquibase.locks.LiquibaseLockAdapter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.IntStream;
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
 * AC16 on Locks: each connection's Liquibase lock is inspected through the lock service; a release
 * on a protected environment stays blocked until the exact connection name is typed; a release runs
 * as a RELEASE_LOCK operation through the Liquibase lock adapter and is audited as the logged-in user.
 */
@SpringBootTest(classes = LiquibaseUiApplication.class)
@Import(LocksViewTest.InlineBackgroundTasks.class)
@WithMockUser(username = "olivia", roles = "OPERATOR")
class LocksViewTest extends SpringBrowserlessTest {

  private static final TestServerDirectories DIRECTORIES = TestServerDirectories.create("lbui-locks");
  private static final LockInfo FREE = new LockInfo(false, null, null);

  @MockitoBean
  private GitStatusPort gitStatusPort;

  @MockitoBean
  private LiquibaseLockAdapter lockAdapter;

  @MockitoBean
  private AuditRepository auditRepository;

  @Autowired
  private ApplicationContext context;

  private final AtomicBoolean prodReleased = new AtomicBoolean();
  private Path root;
  private DatabaseConnection dev;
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
  void threeEnvironments_stagingAndProductionLocked() throws IOException {
    when(gitStatusPort.status(any(), any())).thenReturn(new GitStatusPort.GitStatus(Optional.of("main"), 0, false));
    root = Files.createDirectories(DIRECTORIES.workspaceRoot().toRealPath().resolve("orders-service"));
    open(true);
    Instant granted = Instant.now().minus(Duration.ofHours(3).plusMinutes(12).plusSeconds(20));
    when(lockAdapter.inspect(dev.id())).thenReturn(FREE);
    when(lockAdapter.inspect(staging.id())).thenReturn(new LockInfo(true, "ci-runner-7 (10.4.2.19)", granted));
    LockInfo prodLock = new LockInfo(true, "deploy-bot", granted);
    when(lockAdapter.inspect(prod.id())).thenAnswer(invocation -> prodReleased.get() ? FREE : prodLock);
    when(lockAdapter.release(any())).thenReturn(true);
    when(lockAdapter.release(prod.id())).thenAnswer(invocation -> {
      prodReleased.set(true);
      return true;
    });
  }

  @Test
  void inspectsEveryConnectionInRankOrder_andOffersReleaseOnlyForHeldLocks() {
    navigate(LocksView.class);

    assertThat($(Paragraph.class).id("locks-summary").getText())
        .isEqualTo("2 connections are locked. A lock left by a crashed run blocks every further execution until it is released.");
    assertThat(column(0)).containsExactly("orders@dev", "orders@staging", "orders@prod");
    assertThat(states()).containsExactly("free", "locked", "locked");
    assertThat(column(2)).containsExactly("—", "ci-runner-7 (10.4.2.19)", "deploy-bot");
    assertThat(column(4)).containsExactly("—", "3 h 12 m", "3 h 12 m");
    assertThat(actionButton(0)).isEmpty();
    assertThat(actionButton(1)).get().extracting(Button::getText).isEqualTo("Release lock…");
    assertThat(actionButton(2)).isPresent();
    verify(lockAdapter, never()).release(any());
  }

  @Test
  void protectedRelease_isBlockedUntilTheTypedNameMatches_thenRunsThroughLiquibase_andIsAudited() {
    navigate(LocksView.class);

    test(actionButton(2).orElseThrow()).click();
    Button confirm = $(Button.class).id("locks-release-confirm");
    assertThat($(Dialog.class).id("locks-release-dialog").isOpened()).isTrue();
    assertThat(confirm.isEnabled()).isFalse();

    TypedConfirmationField typed = $(TypedConfirmationField.class).id("locks-release-confirmation");
    test(typed).setValue("orders@PROD");
    assertThat(confirm.isEnabled()).as("exact match only").isFalse();
    verify(lockAdapter, never()).release(any());

    test(typed).setValue("orders@prod");
    assertThat(confirm.isEnabled()).isTrue();
    test(confirm).click();

    verify(lockAdapter).release(prod.id());
    ArgumentCaptor<AuditEvent> events = ArgumentCaptor.forClass(AuditEvent.class);
    verify(auditRepository, times(2)).append(events.capture());
    assertThat(events.getAllValues()).extracting(AuditEvent::actor).containsOnly("olivia");
    assertThat(events.getAllValues()).extracting(AuditEvent::connectionId).containsOnly(prod.id());
    assertThat(events.getAllValues().getLast().eventType()).isEqualTo("LOCK_RELEASED");
    assertThat(events.getAllValues().getLast().operationType()).isEqualTo(OperationType.RELEASE_LOCK.name());
    assertThat(test($(Notification.class).last()).getText()).startsWith("Lock released on orders@prod. Audit id: ");
    assertThat(states()).as("re-inspected").containsExactly("free", "locked", "free");
  }

  @Test
  void unprotectedRelease_needsOnlyTheConfirmation_andCancelReleasesNothing() {
    navigate(LocksView.class);

    test(actionButton(1).orElseThrow()).click();
    assertThat($(TypedConfirmationField.class).withId("locks-release-confirmation").exists()).isFalse();
    assertThat($(Button.class).id("locks-release-confirm").isEnabled()).isTrue();
    test($(Button.class).id("locks-release-cancel")).click();
    verify(lockAdapter, never()).release(any());

    test(actionButton(1).orElseThrow()).click();
    test($(Button.class).id("locks-release-confirm")).click();

    verify(lockAdapter).release(staging.id());
  }

  @Test
  void connectionThatCannotBeInspected_isShownUnavailable_withoutHidingTheOthers() {
    when(lockAdapter.inspect(staging.id())).thenThrow(new CoreException(ErrorCode.VAULT_LOCKED, "vault locked"));

    navigate(LocksView.class);

    assertThat(states()).containsExactly("free", "unavailable", "locked");
    assertThat(column(2).get(1)).isNotBlank().doesNotContain("vault locked").doesNotStartWith("!");
    assertThat($(Paragraph.class).id("locks-summary").getText()).startsWith("1 connection is locked.");
  }

  @Test
  void refresh_inspectsAgain() {
    navigate(LocksView.class);
    when(lockAdapter.inspect(staging.id())).thenReturn(FREE);

    test($(Button.class).id("locks-refresh")).click();

    assertThat(states()).containsExactly("free", "free", "locked");
  }

  @Test
  void logicalDatabaseWithoutConnections_showsTheEmptyState() {
    open(false);

    navigate(LocksView.class);

    assertThat($(Paragraph.class).id("locks-empty").getText())
        .startsWith("The selected logical database has no connections.");
    assertThat($(Grid.class).withId("locks-grid").exists()).isFalse();
  }

  @Test
  void pageTitleAndTranslations() {
    LocksView view = navigate(LocksView.class);

    assertThat(view.getPageTitle()).isEqualTo("Locks · liquibase-ui");
    assertThat(view.getElement().getOuterHTML()).doesNotContain("!locks").doesNotContain("!error");
  }

  // ---- fixtures -------------------------------------------------------------------------------

  private void open(boolean withConnections) {
    Environment devEnvironment = new Environment(EnvironmentId.random(), "dev", new EnvironmentRank(1), false);
    Environment stagingEnvironment = new Environment(EnvironmentId.random(), "staging", new EnvironmentRank(2), false);
    Environment prodEnvironment = new Environment(EnvironmentId.random(), "production", new EnvironmentRank(3), true);
    LogicalDatabase orders = new LogicalDatabase(LogicalDatabaseId.random(), "orders",
        new ChangelogRoots(Path.of("ddl/changelog.yaml"), null));
    dev = connection("orders@dev", devEnvironment, orders);
    staging = connection("orders@staging", stagingEnvironment, orders);
    prod = connection("orders@prod", prodEnvironment, orders);
    Project project = new Project(ProjectId.random(), "orders-service", 1, root,
        List.of(prodEnvironment, devEnvironment, stagingEnvironment), List.of(orders),
        withConnections ? List.of(prod, staging, dev) : List.of());
    context.getBean(ProjectSession.class).open(project, root);
  }

  /** The row's Release button, rendered only for a held lock. */
  private Optional<Button> actionButton(int row) {
    return Optional.of(grid().getCellComponent(row, LocksView.ACTION_COLUMN))
        .filter(Button.class::isInstance).map(Button.class::cast);
  }

  @SuppressWarnings("unchecked")
  private GridTester<Grid<Row>, Row> grid() {
    return test((Grid<Row>) $(Grid.class).id("locks-grid"));
  }

  private List<String> column(int column) {
    GridTester<Grid<Row>, Row> grid = grid();
    return IntStream.range(0, grid.size()).mapToObj(row -> grid.getCellText(row, column)).toList();
  }

  private List<String> states() {
    GridTester<Grid<Row>, Row> grid = grid();
    return IntStream.range(0, grid.size())
        .mapToObj(row -> grid.getCellComponent(row, LocksView.STATE_COLUMN).getElement().getAttribute("data-lock"))
        .toList();
  }

  private static DatabaseConnection connection(String name, Environment environment, LogicalDatabase database) {
    return new DatabaseConnection(ConnectionId.random(), name, environment.id(), database.id(), EngineType.POSTGRESQL,
        new ConnectionEndpoint(environment.name() + "-db", 5432, "orders", null), "orders_app", CredentialId.random(),
        new ArtifactId("sha", "local:file:pg.jar"));
  }

  @Test
  void summaryAndRefresh_shareOneRow_andRefreshIsASmallSecondaryButtonWithoutIcon() {
    navigate(LocksView.class);

    Button refresh = $(Button.class).id("locks-refresh");
    assertThat(refresh.getParent().orElseThrow()).isSameAs($(Paragraph.class).id("locks-summary").getParent().orElseThrow());
    assertThat(refresh.getParent().orElseThrow().getElement().getClassList()).contains("lbui-locks-bar");
    assertThat(refresh.getThemeNames()).contains("small").doesNotContain("primary", "tertiary");
    assertThat(refresh.getIcon()).isNull();
  }

  @Test
  void page_carriesItsDesignWidthClass() {
    navigate(LocksView.class);

    assertThat(getCurrentView().getElement().getClassList()).contains("lbui-page", "lbui-page--narrow")
        .doesNotContain("lbui-page--wide");
  }
}
