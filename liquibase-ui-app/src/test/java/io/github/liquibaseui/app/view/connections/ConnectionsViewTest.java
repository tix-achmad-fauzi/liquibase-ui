package io.github.liquibaseui.app.view.connections;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.vaadin.browserless.SpringBrowserlessTest;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.confirmdialog.ConfirmDialog;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.textfield.IntegerField;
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
import io.github.liquibaseui.core.error.ErrorCode;
import io.github.liquibaseui.core.port.ConnectionTester;
import io.github.liquibaseui.core.port.ConnectionTester.ConnectionTestResult;
import io.github.liquibaseui.core.port.GitStatusPort;
import io.github.liquibaseui.core.port.SecretStore;
import io.github.liquibaseui.core.service.ProjectService;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicReference;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;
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

/** FR-V7-08 / AC6 / AC7: capability-driven form, vault-only secrets, async test, ADMIN-only edits. */
@SpringBootTest(classes = LiquibaseUiApplication.class)
@Import(ConnectionsViewTest.InlineBackgroundTasks.class)
class ConnectionsViewTest extends SpringBrowserlessTest {

  private static final TestServerDirectories DIRECTORIES = TestServerDirectories.create("lbui-connections");
  private static final char[] MASTER_PASSWORD = "master-password-for-tests".toCharArray();
  private static final String DRIVER_JAR = "pg-test.jar";

  @MockitoBean
  private GitStatusPort gitStatusPort;

  @MockitoBean
  private ConnectionTester connectionTester;

  @Autowired
  private ApplicationContext context;

  @Autowired
  private ProjectService projectService;

  @Autowired
  private SecretStore secretStore;

  private Path root;
  private ArtifactId driverId;
  private DatabaseConnection ordersDev;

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
  void openProject() throws IOException {
    when(gitStatusPort.status(any(), any())).thenReturn(new GitStatusPort.GitStatus(Optional.of("main"), 0, false));
    Path workspace = DIRECTORIES.workspaceRoot().toRealPath();
    clear(workspace);
    root = Files.createDirectories(workspace.resolve("orders-service"));
    Path driverJar = writeDriverJar(DIRECTORIES.dataDir().resolve("drivers"));
    driverId = new ArtifactId(sha256(driverJar), "local:file:" + DRIVER_JAR);
    secretStore.unlock(MASTER_PASSWORD.clone(), Duration.ofMinutes(15));

    Project initialized = projectService.initialize(root, "orders-service");
    LogicalDatabase orders = new LogicalDatabase(
        LogicalDatabaseId.random(), "orders", new ChangelogRoots(Path.of("db/changelog.yaml"), null));
    Environment dev = initialized.environments().getFirst();
    ordersDev = new DatabaseConnection(ConnectionId.random(), "orders@dev", dev.id(), orders.id(), EngineType.POSTGRESQL,
        new ConnectionEndpoint("db.internal", 5432, "orders", null), "orders_app", CredentialId.random(), driverId);
    Project project = projectService.save(new Project(initialized.id(), initialized.name(), 1, root,
        initialized.environments(), List.of(orders), List.of(ordersDev)));
    projectSession().open(project, root);
  }

  @Test
  @WithMockUser(username = "ada", roles = "ADMIN")
  void formVariant_followsTheEngineCapabilities() {
    navigate(ConnectionsView.class);
    test($(Button.class).id("connection-new")).click();

    assertThat(shown(TextField.class, "connection-host")).isTrue();
    assertThat($(IntegerField.class).id("connection-port").getValue()).as("engine default port").isEqualTo(5432);
    assertThat(shown(Checkbox.class, "connection-tunnelEnabled")).isTrue();
    assertThat(shown(TextField.class, "connection-connectionString")).isFalse();

    selectEngine("SQLite");
    assertThat(shown(TextField.class, "connection-host")).isFalse();
    assertThat($(TextField.class).id("connection-urlOverride").getLabel()).isEqualTo("JDBC URL");
    assertThat(shown(Checkbox.class, "connection-tunnelEnabled")).as("SQLite has no tunnel").isFalse();

    selectEngine("MongoDB");
    assertThat(shown(TextField.class, "connection-connectionString")).isTrue();
    assertThat(shown(ComboBox.class, "connection-extension")).isTrue();
    assertThat(shown(TextField.class, "connection-urlOverride")).isFalse();

    selectEngine("MySQL");
    assertThat($(IntegerField.class).id("connection-port").getValue()).as("default port follows the engine").isEqualTo(3306);
  }

  @Test
  @WithMockUser(username = "ada", roles = "ADMIN")
  void save_writesOnlyTheCredentialRefToTheDescriptor_andThePasswordToTheVault() throws IOException {
    navigate(ConnectionsView.class);
    test($(Button.class).id("connection-new")).click();
    test($(TextField.class).id("connection-name")).setValue("orders@staging");
    test($(TextField.class).id("connection-host")).setValue("staging-db.internal");
    test($(TextField.class).id("connection-database")).setValue("orders");
    test($(TextField.class).id("connection-username")).setValue("orders_app");
    test(driverCombo()).selectItem(DRIVER_JAR);
    test($(PasswordField.class).id("connection-password")).setValue("s3cret-pw");

    test($(Button.class).id("connection-save")).click();

    assertThat(notificationTexts()).containsExactly("Saved to liquibase-ui.yaml.");
    String yaml = Files.readString(root.resolve("liquibase-ui.yaml"));
    DatabaseConnection saved = projectSession().project().orElseThrow().connections().stream()
        .filter(connection -> connection.name().equals("orders@staging")).findFirst().orElseThrow();
    assertThat(yaml).contains("orders@staging").contains(saved.credentialRef().value().toString())
        .doesNotContain("s3cret-pw");
    assertThat(new String(secretStore.get(saved.credentialRef()).orElseThrow())).isEqualTo("s3cret-pw");
    assertThat($(PasswordField.class).id("connection-password").getValue()).as("never echoed back").isEmpty();
  }

  @Test
  @WithMockUser(username = "ada", roles = "ADMIN")
  void save_withLockedVault_isRefusedAndWritesNothing() throws IOException {
    navigate(ConnectionsView.class);
    selectConnection(0);
    secretStore.lock();
    test($(PasswordField.class).id("connection-password")).setValue("new-secret");
    test($(TextField.class).id("connection-username")).setValue("changed_user");

    test($(Button.class).id("connection-save")).click();

    assertThat(notificationTexts()).singleElement().asString().contains("vault is locked");
    assertThat(Files.readString(root.resolve("liquibase-ui.yaml"))).doesNotContain("changed_user");
  }

  @Test
  @WithMockUser(username = "ada", roles = "ADMIN")
  void testConnection_success_usesTheVaultPassword_andMarksTheRowOk() {
    secretStore.put(ordersDev.credentialRef(), "vault-pw".toCharArray());
    AtomicReference<String> passwordSeen = new AtomicReference<>();
    when(connectionTester.test(any(), any())).thenAnswer(invocation -> {
      passwordSeen.set(new String((char[]) invocation.getArgument(1)));
      return ConnectionTestResult.success("Connection successful");
    });
    navigate(ConnectionsView.class);
    selectConnection(0);

    test($(Button.class).id("connection-test")).click();

    assertThat(passwordSeen.get()).isEqualTo("vault-pw");
    assertThat(notificationTexts()).containsExactly("Connection successful.");
    assertThat(connectionRowText(0)).contains("OK");
    assertThat(testBannerText()).contains("Connection successful");
  }

  @Test
  @WithMockUser(username = "ada", roles = "ADMIN")
  void testConnection_failure_showsTheTranslatedCode_neverTheRawMessage() {
    when(connectionTester.test(any(), any())).thenReturn(ConnectionTestResult.failure(
        ErrorCode.AUTHENTICATION_FAILED, "FATAL: password authentication failed for orders_app:pw@db"));
    navigate(ConnectionsView.class);
    selectConnection(0);

    test($(Button.class).id("connection-test")).click();

    List<String> notifications = notificationTexts();
    assertThat(notifications).hasSize(1);
    assertThat(notifications.getFirst()).doesNotContain("FATAL").doesNotContain("pw@db");
    assertThat(connectionRowText(0)).contains("AUTHENTICATION_FAILED");
    assertThat(testBannerText()).contains("AUTHENTICATION_FAILED").doesNotContain("FATAL").doesNotContain("pw@db");
  }

  @Test
  @WithMockUser(username = "ada", roles = "ADMIN")
  void testConnection_passesTheSshTunnelProfileToTheTester() {
    AtomicReference<DatabaseConnection> tested = new AtomicReference<>();
    when(connectionTester.test(any(), any())).thenAnswer(invocation -> {
      tested.set(invocation.getArgument(0));
      return ConnectionTestResult.success("ok");
    });
    navigate(ConnectionsView.class);
    selectConnection(0);
    test($(Checkbox.class).id("connection-tunnelEnabled")).check();
    test($(TextField.class).id("connection-sshHost")).setValue("bastion.internal");
    test($(TextField.class).id("connection-sshUser")).setValue("ops");
    test($(TextField.class).id("connection-remoteHost")).setValue("db.internal");
    test($(IntegerField.class).id("connection-remotePort")).setValue(5432);

    test($(Button.class).id("connection-test")).click();

    DatabaseConnection.SshTunnelProfile tunnel = tested.get().sshTunnelProfileOptional().orElseThrow();
    assertThat(tunnel.sshHost()).isEqualTo("bastion.internal");
    assertThat(tunnel.sshPort()).isEqualTo(22);
  }

  @Test
  @WithMockUser(username = "ada", roles = "ADMIN")
  void testConnection_forConnectionStringEngines_isNotSupportedYet() throws IOException {
    writeJar(DIRECTORIES.dataDir().resolve("extensions"), "mongo-ext.jar", "ext.txt", "extension");
    navigate(ConnectionsView.class);
    selectConnection(0);
    selectEngine("MongoDB");
    test($(TextField.class).id("connection-connectionString")).setValue("mongodb://mongo:27017");
    test($(ComboBox.class).id("connection-extension")).selectItem("mongo-ext.jar");

    test($(Button.class).id("connection-test")).click();

    assertThat(notificationTexts()).containsExactly("Testing is not supported for this engine yet.");
    verify(connectionTester, never()).test(any(), any());
  }

  @Test
  @WithMockUser(username = "olivia", roles = "OPERATOR")
  void operator_seesConnectionsReadOnly_butCanTestThem() {
    when(connectionTester.test(any(), any())).thenReturn(ConnectionTestResult.success("ok"));
    navigate(ConnectionsView.class);
    selectConnection(0);

    assertThat($(Button.class).withId("connection-new").exists()).isFalse();
    assertThat($(Button.class).withId("connection-import").exists()).isFalse();
    assertThat($(Button.class).withId("connection-save").exists()).isFalse();
    assertThat($(PasswordField.class).withId("connection-password").exists()).isFalse();
    assertThat($(Button.class).withId("environment-add").exists()).isFalse();
    assertThat($(Button.class).withId("logical-database-add").exists()).isFalse();
    assertThat($(TextField.class).id("connection-name").isReadOnly()).isTrue();
    assertThat($(TextField.class).id("connection-name").getValue()).isEqualTo("orders@dev");

    test($(Button.class).id("connection-test")).click();
    assertThat(notificationTexts()).containsExactly("Connection successful.");
  }

  @Test
  @WithMockUser(username = "ada", roles = "ADMIN")
  void save_afterAnotherSessionChangedTheDescriptor_reloadsInsteadOfOverwriting() throws IOException {
    navigate(ConnectionsView.class);
    selectConnection(0);
    Project external = projectSession().project().orElseThrow();
    Environment renamed = new Environment(external.environments().getFirst().id(), "development",
        new EnvironmentRank(1), false);
    projectService.save(ProjectEdits.withEnvironments(external, List.of(renamed)));
    Path descriptor = root.resolve("liquibase-ui.yaml");
    Files.setLastModifiedTime(descriptor, FileTime.from(Instant.now().plusSeconds(60)));

    test($(TextField.class).id("connection-username")).setValue("changed_user");
    test($(Button.class).id("connection-save")).click();

    assertThat(notificationTexts()).singleElement().asString().startsWith("Someone else changed this project");
    assertThat(Files.readString(descriptor)).contains("development").doesNotContain("changed_user");
    assertThat(projectSession().project().orElseThrow().environments().getFirst().name()).isEqualTo("development");
  }

  @Test
  @WithMockUser(username = "ada", roles = "ADMIN")
  void logicalDatabase_canBeAdded_withPathsConfinedToTheProject() throws IOException {
    navigate(ConnectionsView.class);

    test($(Button.class).id("logical-database-add")).click();
    test($(TextField.class).id("logical-database-name")).setValue("billing");
    test($(TextField.class).id("logical-database-ddl")).setValue("../outside.yaml");
    test($(Button.class).id("logical-database-save")).click();
    assertThat($(TextField.class).id("logical-database-ddl").isInvalid()).isTrue();

    test($(TextField.class).id("logical-database-ddl")).setValue("db/billing.yaml");
    test($(Button.class).id("logical-database-save")).click();

    assertThat(Files.readString(root.resolve("liquibase-ui.yaml"))).contains("billing").contains("db/billing.yaml");
    assertThat(projectSession().project().orElseThrow().logicalDatabases()).extracting(LogicalDatabase::name)
        .containsExactly("orders", "billing");
  }

  @Test
  @WithMockUser(username = "ada", roles = "ADMIN")
  void environments_takenRankIsRejected_andReorderAsksForConfirmation() throws IOException {
    navigate(ConnectionsView.class);

    test($(Button.class).id("environment-add")).click();
    test($(TextField.class).id("environment-name")).setValue("staging");
    test($(IntegerField.class).id("environment-rank")).setValue(1);
    test($(Button.class).id("environment-save")).click();
    assertThat($(IntegerField.class).id("environment-rank").isInvalid()).as("rank 1 is dev's").isTrue();

    test($(IntegerField.class).id("environment-rank")).setValue(2);
    test($(Checkbox.class).id("environment-protected")).check();
    test($(Button.class).id("environment-save")).click();
    assertThat(Files.readString(root.resolve("liquibase-ui.yaml"))).contains("staging");

    editEnvironment("staging");
    test($(IntegerField.class).id("environment-rank")).setValue(0);
    test($(Button.class).id("environment-save")).click();
    assertThat($(IntegerField.class).id("environment-rank").isInvalid()).isTrue();
    test($(IntegerField.class).id("environment-rank")).setValue(5);
    test($(Button.class).id("environment-save")).click();
    assertThat($(ConfirmDialog.class).withId("environment-reorder-dialog").exists())
        .as("same order: no warning").isFalse();

    editEnvironment("dev");
    test($(IntegerField.class).id("environment-rank")).setValue(9);
    test($(Button.class).id("environment-save")).click();
    test($(ConfirmDialog.class).id("environment-reorder-dialog")).confirm();
    assertThat(projectSession().project().orElseThrow().environments())
        .filteredOn(environment -> environment.name().equals("dev"))
        .singleElement().extracting(environment -> environment.rank().value()).isEqualTo(9);
  }

  @Test
  @WithMockUser(username = "ada", roles = "ADMIN")
  void importProperties_addsAConnectionWithoutTheSecret() throws IOException {
    Files.writeString(root.resolve("liquibase.properties"), """
        url=jdbc:postgresql://db:5432/orders
        username=app
        password=s3cret-value
        liquibase.hub.mode=off
        """);
    navigate(ConnectionsView.class);

    test($(Button.class).id("connection-import")).click();

    assertThat(notificationTexts()).singleElement().asString()
        .contains("Secret keys skipped: 1").contains("Unsupported keys ignored: 1");
    assertThat(Files.readString(root.resolve("liquibase-ui.yaml"))).doesNotContain("s3cret-value");
    assertThat(connectionGrid().getListDataView().getItemCount()).isEqualTo(2);
  }

  @Test
  @WithMockUser(username = "ada", roles = "ADMIN")
  void everyStringIsTranslated() {
    ConnectionsView view = navigate(ConnectionsView.class);
    selectConnection(0);

    assertThat(view.getElement().getOuterHTML()).doesNotContain("!connections").doesNotContain("!error");
    assertThat(view.getPageTitle()).isEqualTo("Connections · liquibase-ui");
  }

  // ---- helpers --------------------------------------------------------------------------------

  /** Clicks the row's Edit button; component cells exist only once the grid renders them. */
  @SuppressWarnings("unchecked")
  private void editEnvironment(String name) {
    var grid = test((Grid<Environment>) $(Grid.class).id("environment-grid"));
    for (int row = 0; row < grid.size(); row++) {
      if (grid.getRow(row).name().equals(name)) {
        test((Button) grid.getCellComponent(row, "actions")).click();
        return;
      }
    }
    throw new AssertionError("no environment " + name);
  }

  private String testBannerText() {
    return $(com.vaadin.flow.component.html.Div.class).id("connection-test-result").getElement().getTextRecursively();
  }

  private void selectConnection(int row) {
    test(connectionGrid()).select(row);
  }

  private String connectionRowText(int row) {
    return test(connectionGrid()).getCellComponent(row, "connection").getElement().getTextRecursively();
  }

  @SuppressWarnings("unchecked")
  private Grid<DatabaseConnection> connectionGrid() {
    return (Grid<DatabaseConnection>) $(Grid.class).id("connection-grid");
  }

  @SuppressWarnings("unchecked")
  private ComboBox<ArtifactId> driverCombo() {
    return (ComboBox<ArtifactId>) $(ComboBox.class).id("connection-driver");
  }

  @SuppressWarnings("unchecked")
  private void selectEngine(String label) {
    test((ComboBox<EngineType>) $(ComboBox.class).id("connection-engineType")).selectItem(label);
  }

  private boolean shown(Class<? extends com.vaadin.flow.component.Component> type, String id) {
    return $(type).withId(id).exists();
  }

  private List<String> notificationTexts() {
    roundTrip();
    return $(Notification.class).all().stream().map(notification -> test(notification).getText()).toList();
  }

  private ProjectSession projectSession() {
    return context.getBean(ProjectSession.class);
  }

  private static Path writeDriverJar(Path directory) throws IOException {
    return writeJar(directory, DRIVER_JAR, "META-INF/services/java.sql.Driver", "org.example.TestDriver\n");
  }

  /** Writes a one-entry JAR once; later calls keep the file, so its SHA-256 stays stable. */
  private static Path writeJar(Path directory, String name, String entry, String content) throws IOException {
    Files.createDirectories(directory);
    Path jar = directory.resolve(name);
    if (Files.exists(jar)) {
      return jar;
    }
    try (OutputStream file = Files.newOutputStream(jar); JarOutputStream out = new JarOutputStream(file, new Manifest())) {
      out.putNextEntry(new JarEntry(entry));
      out.write(content.getBytes(StandardCharsets.UTF_8));
      out.closeEntry();
    }
    return jar;
  }

  private static String sha256(Path file) throws IOException {
    try {
      return java.util.HexFormat.of().formatHex(
          java.security.MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(file)));
    } catch (java.security.NoSuchAlgorithmException exception) {
      throw new IllegalStateException(exception);
    }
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

  @Test
  @WithMockUser(username = "ada", roles = "ADMIN")
  void formHeader_putsTheEnginePillNextToTheTitle_andTheButtonsAtTheRight() {
    navigate(ConnectionsView.class);
    test($(Button.class).id("connection-new")).click();

    com.vaadin.flow.component.html.Span title = $(com.vaadin.flow.component.html.Span.class).id("connection-form-title");
    com.vaadin.flow.component.Component heading = title.getParent().orElseThrow();
    assertThat(heading.getElement().getClassList()).contains("lbui-connection-title");
    assertThat(heading.getChildren().anyMatch(child -> child.hasClassName("lbui-pill"))).isTrue();
    assertThat($(Button.class).id("connection-test").findAncestor(com.vaadin.flow.component.card.Card.class))
        .isSameAs(heading.findAncestor(com.vaadin.flow.component.card.Card.class));
    assertThat(heading.findAncestor(com.vaadin.flow.component.card.Card.class).getHeaderSuffix()
        .getElement().getTextRecursively()).contains("Test connection").doesNotContain("PostgreSQL");
  }

  @Test
  @WithMockUser(username = "ada", roles = "ADMIN")
  void page_carriesItsDesignWidthClass() {
    navigate(ConnectionsView.class);

    assertThat(getCurrentView().getElement().getClassList()).contains("lbui-page", "lbui-page--wide")
        .doesNotContain("lbui-page--narrow");
  }
}
