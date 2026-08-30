package io.github.liquibaseui.app.view;

import java.util.List;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import org.springframework.stereotype.Component;

@Component
public class DriverInventoryController {

  @FXML
  private Label driversDirectoryLabel;
  @FXML
  private Label extensionsDirectoryLabel;
  @FXML
  private Label missingDriverBannerLabel;
  @FXML
  private TableView<DriverRow> inventoryTableView;

  @FXML
  public void initialize() {
    driversDirectoryLabel.setText("~/.liquibase-ui/drivers");
    extensionsDirectoryLabel.setText("~/.liquibase-ui/extensions");
    configureColumns();
    rescanDirectories();
  }

  @FXML
  public void rescanDirectories() {
    inventoryTableView.setItems(FXCollections.observableArrayList(
        new DriverRow("org.postgresql:postgresql:42.7.3", "driver", "loaded", "sha256-postgres"),
        new DriverRow("org.liquibase.ext:liquibase-mongodb:4.32.0", "extension", "loaded", "sha256-liquibase-mongodb"),
        new DriverRow("org.mongodb:mongodb-driver-sync:5.1.2", "dependency", "missing", "sha256-mongodb-driver")
    ));
    missingDriverBannerLabel.setText(
        "DRIVER_MISSING: MongoDB bundle dependency not found.\n"
            + "Install org.mongodb:mongodb-driver-sync:5.1.2 into ~/.liquibase-ui/drivers."
    );
    missingDriverBannerLabel.setVisible(true);
    missingDriverBannerLabel.setManaged(true);
  }

  private void configureColumns() {
    TableColumn<DriverRow, String> coordinates = new TableColumn<>("Coordinates");
    coordinates.setCellValueFactory(value -> new ReadOnlyStringWrapper(value.getValue().coordinates()));
    coordinates.setPrefWidth(310);
    coordinates.setSortable(false);

    TableColumn<DriverRow, String> type = new TableColumn<>("Type");
    type.setCellValueFactory(value -> new ReadOnlyStringWrapper(value.getValue().type()));
    type.setPrefWidth(120);
    type.setSortable(false);

    TableColumn<DriverRow, String> status = new TableColumn<>("Status");
    status.setCellValueFactory(value -> new ReadOnlyStringWrapper(value.getValue().status()));
    status.setPrefWidth(120);
    status.setSortable(false);

    TableColumn<DriverRow, String> sha256 = new TableColumn<>("SHA-256");
    sha256.setCellValueFactory(value -> new ReadOnlyStringWrapper(value.getValue().sha256()));
    sha256.setPrefWidth(260);
    sha256.setSortable(false);

    inventoryTableView.getColumns().setAll(List.of(coordinates, type, status, sha256));
    inventoryTableView.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
  }

  private record DriverRow(String coordinates, String type, String status, String sha256) {
  }
}
