package io.github.liquibaseui.app.view;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.liquibaseui.app.viewmodel.ProjectStateViewModel;
import io.github.liquibaseui.core.domain.project.Project;
import io.github.liquibaseui.core.port.ProjectRepository;
import io.github.liquibaseui.engine.tunnel.SshTunnelGateway;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.ResourceBundle;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import javafx.application.Platform;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class ConnectionsViewControllerTunnelTest {

  private static final AtomicBoolean FX_STARTED = new AtomicBoolean(false);

  @BeforeAll
  static void startFxToolkit() throws Exception {
    if (FX_STARTED.compareAndSet(false, true)) {
      try {
        CountDownLatch latch = new CountDownLatch(1);
        Platform.startup(latch::countDown);
        assertTrue(latch.await(10, TimeUnit.SECONDS));
      } catch (IllegalStateException ignored) {
        // Toolkit already started by another JavaFX test class in the same JVM.
      }
    }
  }

  @Test
  void testConnection_whenSshTunnelDisabled_usesDirectConnectionPath() throws Exception {
    FakeSshTunnelGateway tunnelGateway = new FakeSshTunnelGateway();
    ConnectionsViewController controller = createController(tunnelGateway);

    onFxThread(() -> {
      controller.initialize();
      controller.toggleSshTunnelAction();
      controller.testConnection();

      Label status = (Label) readField(controller, "connectionStatusLabel");
      assertEquals("Connection successful for orders-dev", status.getText());
      assertEquals(0, tunnelGateway.openCount.get());
    });
  }

  @Test
  void testConnection_whenSshTunnelEnabled_opensAndClosesTunnelBeforeSuccess() throws Exception {
    FakeSshTunnelGateway tunnelGateway = new FakeSshTunnelGateway();
    ConnectionsViewController controller = createController(tunnelGateway);

    onFxThread(() -> {
      controller.initialize();
      ((CheckBox) readField(controller, "sshTunnelEnabledToggle")).setSelected(true);
      controller.toggleSshTunnelAction();
      ((TextField) readField(controller, "sshHostField")).setText("bastion.internal");
      ((TextField) readField(controller, "sshPortField")).setText("22");
      ((TextField) readField(controller, "sshUserField")).setText("deploy");
      ((TextField) readField(controller, "sshPrivateKeyPathField")).setText("/Users/test/.ssh/id_rsa");
      ((TextField) readField(controller, "tunnelLocalPortField")).setText("15432");
      ((TextField) readField(controller, "tunnelRemoteHostField")).setText("localhost");
      ((TextField) readField(controller, "tunnelRemotePortField")).setText("5432");

      controller.testConnection();

      Label status = (Label) readField(controller, "connectionStatusLabel");
      assertTrue(status.getText().contains("Connection successful for orders-dev via SSH tunnel localhost:15432"));
      assertEquals(1, tunnelGateway.openCount.get());
      assertTrue(tunnelGateway.closed);
    });
  }

  private static ConnectionsViewController createController(FakeSshTunnelGateway tunnelGateway) throws Exception {
    ProjectStateViewModel viewModel = new ProjectStateViewModel();
    ResourceBundle messages = ResourceBundle.getBundle("i18n.messages", Locale.ENGLISH);
    ConnectionsViewController controller = new ConnectionsViewController(
        viewModel,
        new NoopProjectRepository(),
        tunnelGateway,
        messages
    );
    setField(controller, "connectionListView", new ListView<>());
    setField(controller, "connectionStatusLabel", new Label());
    setField(controller, "selectedConnectionLabel", new Label());
    setField(controller, "jdbcDetailPane", new VBox());
    setField(controller, "mongoDetailPane", new VBox());
    setField(controller, "jdbcHostField", new TextField());
    setField(controller, "jdbcPortField", new TextField());
    setField(controller, "jdbcDatabaseField", new TextField());
    setField(controller, "mongoConnectionStringField", new TextField());
    setField(controller, "mongoDatabaseField", new TextField());
    setField(controller, "sshTunnelEnabledToggle", new CheckBox());
    setField(controller, "sshTunnelDetailPane", new VBox());
    setField(controller, "sshHostField", new TextField());
    setField(controller, "sshPortField", new TextField());
    setField(controller, "sshUserField", new TextField());
    setField(controller, "sshPrivateKeyPathField", new TextField());
    setField(controller, "tunnelLocalPortField", new TextField());
    setField(controller, "tunnelRemoteHostField", new TextField());
    setField(controller, "tunnelRemotePortField", new TextField());
    return controller;
  }

  private static void setField(Object target, String fieldName, Object value) throws Exception {
    var field = target.getClass().getDeclaredField(fieldName);
    field.setAccessible(true);
    field.set(target, value);
  }

  private static Object readField(Object target, String fieldName) throws Exception {
    var field = target.getClass().getDeclaredField(fieldName);
    field.setAccessible(true);
    return field.get(target);
  }

  private static void onFxThread(FxAction action) throws Exception {
    if (Platform.isFxApplicationThread()) {
      action.run();
      return;
    }
    CountDownLatch latch = new CountDownLatch(1);
    final Throwable[] failure = new Throwable[1];
    Platform.runLater(() -> {
      try {
        action.run();
      } catch (Throwable throwable) {
        failure[0] = throwable;
      } finally {
        latch.countDown();
      }
    });
    assertTrue(latch.await(10, TimeUnit.SECONDS));
    if (failure[0] != null) {
      throw new RuntimeException(failure[0]);
    }
  }

  @FunctionalInterface
  private interface FxAction {
    void run() throws Exception;
  }

  private static final class FakeSshTunnelGateway implements SshTunnelGateway {
    private final AtomicInteger openCount = new AtomicInteger();
    private volatile boolean closed;

    @Override
    public SshTunnelSession open(SshTunnelRequest request) {
      openCount.incrementAndGet();
      return new SshTunnelSession() {
        @Override
        public int localPort() {
          return request.localPort() == 0 ? 15432 : request.localPort();
        }

        @Override
        public void close() {
          closed = true;
        }
      };
    }
  }

  private static final class NoopProjectRepository implements ProjectRepository {
    @Override
    public Optional<Project> load(Path rootPath) {
      return Optional.empty();
    }

    @Override
    public Project initialize(Path rootPath, String projectName) {
      throw new UnsupportedOperationException();
    }

    @Override
    public Project save(Project project) {
      throw new UnsupportedOperationException();
    }

    @Override
    public List<Path> recentProjects() {
      return List.of();
    }

    @Override
    public ImportResult importLiquibaseProperties(Path rootPath, Path propertiesPath) {
      throw new UnsupportedOperationException();
    }
  }
}
