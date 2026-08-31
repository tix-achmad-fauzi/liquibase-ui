package io.github.liquibaseui.app.view;

import io.github.liquibaseui.app.viewmodel.ProjectStateViewModel;
import io.github.liquibaseui.core.domain.project.EngineCapabilities;
import io.github.liquibaseui.core.domain.project.DatabaseConnection;
import io.github.liquibaseui.core.domain.project.EngineType;
import io.github.liquibaseui.core.port.ProjectRepository;
import io.github.liquibaseui.engine.tunnel.JschSshTunnelGateway;
import io.github.liquibaseui.engine.tunnel.SshTunnelGateway;
import java.util.List;
import java.util.Objects;
import java.util.ResourceBundle;
import javafx.collections.ObservableList;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Window;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Component
public class ConnectionsViewController {

  private final ProjectStateViewModel stateViewModel;
  private final ProjectRepository projectRepository;
  private final SshTunnelGateway sshTunnelGateway;
  private final ResourceBundle messages;
  private final ObservableList<ConnectionRow> connectionRows = FXCollections.observableArrayList();

  @FXML
  private ListView<ConnectionRow> connectionListView;
  @FXML
  private Label connectionStatusLabel;
  @FXML
  private Label selectedConnectionLabel;
  @FXML
  private VBox jdbcDetailPane;
  @FXML
  private VBox mongoDetailPane;
  @FXML
  private TextField jdbcHostField;
  @FXML
  private TextField jdbcPortField;
  @FXML
  private TextField jdbcDatabaseField;
  @FXML
  private TextField mongoConnectionStringField;
  @FXML
  private TextField mongoDatabaseField;
  @FXML
  private Button testConnectionButton;
  @FXML
  private Button importPropertiesButton;
  @FXML
  private CheckBox sshTunnelEnabledToggle;
  @FXML
  private VBox sshTunnelDetailPane;
  @FXML
  private TextField sshHostField;
  @FXML
  private TextField sshPortField;
  @FXML
  private TextField sshUserField;
  @FXML
  private TextField sshPrivateKeyPathField;
  @FXML
  private TextField tunnelLocalPortField;
  @FXML
  private TextField tunnelRemoteHostField;
  @FXML
  private TextField tunnelRemotePortField;

  @Autowired
  public ConnectionsViewController(
      ProjectStateViewModel stateViewModel,
      ProjectRepository projectRepository,
      ResourceBundle messages
  ) {
    this(stateViewModel, projectRepository, new JschSshTunnelGateway(), messages);
  }

  ConnectionsViewController(
      ProjectStateViewModel stateViewModel,
      ProjectRepository projectRepository,
      SshTunnelGateway sshTunnelGateway,
      ResourceBundle messages
  ) {
    this.stateViewModel = Objects.requireNonNull(stateViewModel, "stateViewModel is required");
    this.projectRepository = Objects.requireNonNull(projectRepository, "projectRepository is required");
    this.sshTunnelGateway = Objects.requireNonNull(sshTunnelGateway, "sshTunnelGateway is required");
    this.messages = Objects.requireNonNull(messages, "messages are required");
  }

  @FXML
  public void initialize() {
    connectionRows.setAll(
        new ConnectionRow("orders-dev", EngineType.POSTGRESQL, "OK", "localhost:5432/orders"),
        new ConnectionRow("billing-prod", EngineType.MONGODB, "WARN", "mongodb://prod.mongo:27017/billing")
    );
    connectionListView.setItems(connectionRows);
    connectionListView.setCellFactory(list -> new ConnectionRowCell());
    connectionListView.getSelectionModel().selectedItemProperty().addListener((obs, oldValue, newValue) -> showConnection(newValue));
    connectionListView.getSelectionModel().selectFirst();

    selectedConnectionLabel.textProperty().bind(stateViewModel.selectedConnectionProperty());
    connectionStatusLabel.setText("Connection test has not been run yet.");
    toggleSshTunnelAction();
  }

  @FXML
  public void testConnection() {
    ConnectionRow selected = connectionListView.getSelectionModel().getSelectedItem();
    if (selected == null) {
      connectionStatusLabel.setText("Select a connection before running test.");
      return;
    }
    stateViewModel.setSelectedConnection(selected.name());
    if (sshTunnelEnabledToggle != null && sshTunnelEnabledToggle.isSelected()) {
      if (!selected.engineType().capabilities().supportsSshTunnel()) {
        connectionStatusLabel.setText("SSH tunnel is supported for JDBC connections only.");
        return;
      }
      testConnectionWithTunnel(selected);
      return;
    }
    connectionStatusLabel.setText("Connection successful for " + selected.name());
  }

  @FXML
  public void toggleSshTunnelAction() {
    if (sshTunnelEnabledToggle == null || sshTunnelDetailPane == null) {
      return;
    }
    boolean enabled = sshTunnelEnabledToggle.isSelected();
    sshTunnelDetailPane.setManaged(enabled);
    sshTunnelDetailPane.setVisible(enabled);
  }

  private void testConnectionWithTunnel(ConnectionRow selected) {
    String remoteHostFallback = jdbcHostField == null ? null : jdbcHostField.getText();
    int defaultPort = selected.engineType().capabilities().defaultPort() == null
        ? 5432
        : Math.max(selected.engineType().capabilities().defaultPort(), 0);
    int remotePortFallback = parsePort(jdbcPortField == null ? null : jdbcPortField.getText(), defaultPort, "Remote port");
    try (SshTunnelGateway.SshTunnelSession tunnelSession = sshTunnelGateway.open(new SshTunnelGateway.SshTunnelRequest(
        requiredText(sshHostField, "SSH host"),
        parsePort(sshPortField == null ? null : sshPortField.getText(), 22, "SSH port"),
        requiredText(sshUserField, "SSH user"),
        optionalText(sshPrivateKeyPathField),
        requiredText(tunnelRemoteHostField, "Tunnel remote host", remoteHostFallback),
        parsePort(tunnelRemotePortField == null ? null : tunnelRemotePortField.getText(), remotePortFallback, "Tunnel remote port"),
        parsePort(tunnelLocalPortField == null ? null : tunnelLocalPortField.getText(), 0, "Tunnel local port")
    ))) {
      connectionStatusLabel.setText("Connection successful for " + selected.name() + " via SSH tunnel localhost:" + tunnelSession.localPort());
    } catch (RuntimeException exception) {
      connectionStatusLabel.setText("SSH tunnel failed: " + exception.getMessage());
    }
  }

  @FXML
  public void importLiquibasePropertiesAction() {
    Window owner = importPropertiesButton.getScene() == null ? null : importPropertiesButton.getScene().getWindow();
    FileChooser chooser = new FileChooser();
    chooser.setTitle(messages.getString("connections.importDialogTitle"));
    chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Properties", "*.properties"));
    java.io.File selected = chooser.showOpenDialog(owner);
    if (selected == null) {
      return;
    }

    ProjectRepository.ImportResult result = projectRepository.importLiquibaseProperties(
        selected.toPath().getParent(),
        selected.toPath()
    );
    applyImportedProject(result);
  }

  void applyImportedProject(ProjectRepository.ImportResult result) {
    DatabaseConnection importedConnection = result.project().connections().getLast();
    ConnectionRow row = toConnectionRow(importedConnection);
    connectionRows.add(row);
    if (connectionListView != null) {
      connectionListView.getSelectionModel().select(row);
    }
    stateViewModel.setProjectName(result.project().name());
    stateViewModel.setSelectedConnection(importedConnection.name());
    if (connectionStatusLabel != null) {
      connectionStatusLabel.setText(messages.getString("connections.importSuccess") + importedConnection.name());
    }
  }

  private void showConnection(ConnectionRow row) {
    if (row == null) {
      jdbcDetailPane.setManaged(false);
      jdbcDetailPane.setVisible(false);
      mongoDetailPane.setManaged(false);
      mongoDetailPane.setVisible(false);
      return;
    }
    stateViewModel.setSelectedConnection(row.name());
    EngineCapabilities capabilities = row.engineType().capabilities();
    if (capabilities.supportsJdbc()) {
      jdbcDetailPane.setManaged(true);
      jdbcDetailPane.setVisible(true);
      mongoDetailPane.setManaged(false);
      mongoDetailPane.setVisible(false);

      if (capabilities.requiresHostAndPort()) {
        List<String> hostAndDatabase = splitJdbcDetail(row.detail());
        jdbcHostField.setText(hostAndDatabase.get(0));
        jdbcPortField.setText(hostAndDatabase.get(1));
        jdbcDatabaseField.setText(hostAndDatabase.get(2));
        if (tunnelRemoteHostField != null) {
          tunnelRemoteHostField.setText(hostAndDatabase.get(0));
        }
        if (tunnelRemotePortField != null) {
          tunnelRemotePortField.setText(hostAndDatabase.get(1));
        }
      } else {
        jdbcHostField.setText("n/a");
        jdbcPortField.setText("0");
        jdbcDatabaseField.setText(row.detail());
      }

      if (sshTunnelEnabledToggle != null) {
        sshTunnelEnabledToggle.setDisable(!capabilities.supportsSshTunnel());
        if (!capabilities.supportsSshTunnel()) {
          sshTunnelEnabledToggle.setSelected(false);
        }
      }
      toggleSshTunnelAction();
    } else {
      jdbcDetailPane.setManaged(false);
      jdbcDetailPane.setVisible(false);
      mongoDetailPane.setManaged(true);
      mongoDetailPane.setVisible(true);

      mongoConnectionStringField.setText(row.detail());
      mongoDatabaseField.setText("billing");
      if (sshTunnelEnabledToggle != null) {
        sshTunnelEnabledToggle.setDisable(true);
        sshTunnelEnabledToggle.setSelected(false);
      }
      toggleSshTunnelAction();
    }
  }

  private static List<String> splitJdbcDetail(String detail) {
    String normalized = detail == null ? "" : detail.trim();
    String[] hostAndDb = normalized.split("/");
    String hostPort = hostAndDb.length > 0 ? hostAndDb[0] : "";
    String database = hostAndDb.length > 1 ? hostAndDb[1] : "";
    String[] hostPortParts = hostPort.split(":");
    String host = hostPortParts.length > 0 ? hostPortParts[0] : "";
    String port = hostPortParts.length > 1 ? hostPortParts[1] : "";
    return List.of(host, port, database);
  }

  private static ConnectionRow toConnectionRow(DatabaseConnection connection) {
    EngineCapabilities capabilities = connection.engine().capabilities();
    String detail;
    if (!capabilities.supportsJdbc()) {
      detail = connection.endpoint().connectionStringOptional().orElse(connection.endpoint().database());
    } else if (capabilities.requiresHostAndPort()) {
      detail = connection.endpoint().host() + ":" + connection.endpoint().port() + "/" + connection.endpoint().database();
    } else {
      detail = connection.endpoint().jdbcUrlOverrideOptional().orElse(connection.endpoint().database());
    }
    return new ConnectionRow(connection.name(), connection.engine(), "OK", detail);
  }

  private static int parsePort(String value, int fallback, String fieldName) {
    String normalized = value == null ? "" : value.trim();
    if (normalized.isEmpty()) {
      return fallback;
    }
    int parsed = Integer.parseInt(normalized);
    if (parsed < 0 || parsed > 65_535) {
      throw new IllegalArgumentException(fieldName + " must be between 0 and 65535");
    }
    return parsed;
  }

  private static String requiredText(TextField field, String fieldName) {
    return requiredText(field, fieldName, null);
  }

  private static String requiredText(TextField field, String fieldName, String fallback) {
    String value = optionalText(field);
    if (value != null) {
      return value;
    }
    String normalizedFallback = fallback == null ? null : fallback.trim();
    if (normalizedFallback != null && !normalizedFallback.isEmpty()) {
      return normalizedFallback;
    }
    throw new IllegalArgumentException(fieldName + " is required");
  }

  private static String optionalText(TextField field) {
    if (field == null || field.getText() == null) {
      return null;
    }
    String normalized = field.getText().trim();
    return normalized.isEmpty() ? null : normalized;
  }

  private record ConnectionRow(String name, EngineType engineType, String status, String detail) {
  }

  private static final class ConnectionRowCell extends ListCell<ConnectionRow> {
    @Override
    protected void updateItem(ConnectionRow item, boolean empty) {
      super.updateItem(item, empty);
      if (empty || item == null) {
        setText(null);
        getStyleClass().removeAll("connection-row-cell", "connection-row-ok", "connection-row-warn");
        return;
      }
      if (!getStyleClass().contains("connection-row-cell")) {
        getStyleClass().add("connection-row-cell");
      }
      getStyleClass().removeAll("connection-row-ok", "connection-row-warn");
      getStyleClass().add("OK".equals(item.status()) ? "connection-row-ok" : "connection-row-warn");
      setText(item.name() + " | " + item.engineType().name() + " | " + item.status());
    }
  }
}
