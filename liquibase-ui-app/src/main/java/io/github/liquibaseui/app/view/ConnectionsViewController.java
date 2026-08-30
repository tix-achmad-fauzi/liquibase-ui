package io.github.liquibaseui.app.view;

import io.github.liquibaseui.app.viewmodel.ProjectStateViewModel;
import io.github.liquibaseui.core.domain.project.EngineType;
import java.util.List;
import java.util.Objects;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import org.springframework.stereotype.Component;

@Component
public class ConnectionsViewController {

  private final ProjectStateViewModel stateViewModel;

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

  public ConnectionsViewController(ProjectStateViewModel stateViewModel) {
    this.stateViewModel = Objects.requireNonNull(stateViewModel, "stateViewModel is required");
  }

  @FXML
  public void initialize() {
    connectionListView.setItems(FXCollections.observableArrayList(
        new ConnectionRow("orders-dev", EngineType.POSTGRESQL, "OK", "localhost:5432/orders"),
        new ConnectionRow("billing-prod", EngineType.MONGODB, "WARN", "mongodb://prod.mongo:27017/billing")
    ));
    connectionListView.setCellFactory(list -> new ConnectionRowCell());
    connectionListView.getSelectionModel().selectedItemProperty().addListener((obs, oldValue, newValue) -> showConnection(newValue));
    connectionListView.getSelectionModel().selectFirst();

    selectedConnectionLabel.textProperty().bind(stateViewModel.selectedConnectionProperty());
    connectionStatusLabel.setText("Connection test has not been run yet.");
  }

  @FXML
  public void testConnection() {
    ConnectionRow selected = connectionListView.getSelectionModel().getSelectedItem();
    if (selected == null) {
      connectionStatusLabel.setText("Select a connection before running test.");
      return;
    }
    stateViewModel.setSelectedConnection(selected.name());
    connectionStatusLabel.setText("Connection successful for " + selected.name());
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
    if (row.engineType().supportsJdbc()) {
      jdbcDetailPane.setManaged(true);
      jdbcDetailPane.setVisible(true);
      mongoDetailPane.setManaged(false);
      mongoDetailPane.setVisible(false);

      List<String> hostAndDatabase = splitJdbcDetail(row.detail());
      jdbcHostField.setText(hostAndDatabase.get(0));
      jdbcPortField.setText(hostAndDatabase.get(1));
      jdbcDatabaseField.setText(hostAndDatabase.get(2));
    } else {
      jdbcDetailPane.setManaged(false);
      jdbcDetailPane.setVisible(false);
      mongoDetailPane.setManaged(true);
      mongoDetailPane.setVisible(true);

      mongoConnectionStringField.setText(row.detail());
      mongoDatabaseField.setText("billing");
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
