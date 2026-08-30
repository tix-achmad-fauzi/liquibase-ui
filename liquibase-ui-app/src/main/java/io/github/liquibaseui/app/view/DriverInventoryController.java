package io.github.liquibaseui.app.view;

import io.github.liquibaseui.core.port.ArtifactRegistry;
import java.nio.file.Path;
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

  private final ArtifactRegistry artifactRegistry;
  private final Path appHomeDirectory;

  @FXML
  private Label driversDirectoryLabel;
  @FXML
  private Label extensionsDirectoryLabel;
  @FXML
  private Label missingDriverBannerLabel;
  @FXML
  private TableView<DriverRow> inventoryTableView;

  public DriverInventoryController(ArtifactRegistry artifactRegistry, Path appHomeDirectory) {
    this.artifactRegistry = artifactRegistry;
    this.appHomeDirectory = appHomeDirectory;
  }

  @FXML
  public void initialize() {
    driversDirectoryLabel.setText(appHomeDirectory.resolve("drivers").toString());
    extensionsDirectoryLabel.setText(appHomeDirectory.resolve("extensions").toString());
    configureColumns();
    rescanDirectories();
  }

  @FXML
  public void rescanDirectories() {
    ArtifactRegistry.RegistrySnapshot snapshot = artifactRegistry.scan(
        appHomeDirectory.resolve("drivers"),
        appHomeDirectory.resolve("extensions")
    );

    List<DriverRow> rows = new java.util.ArrayList<>();
    snapshot.drivers().forEach(driver -> rows.add(new DriverRow(
        driver.id().mavenCoordinates(),
        "driver",
        driver.valid() ? "loaded" : "invalid",
        driver.id().sha256()
    )));
    snapshot.extensions().forEach(extension -> rows.add(new DriverRow(
        extension.id().mavenCoordinates(),
        "extension",
        extension.valid() ? "loaded" : "invalid",
        extension.id().sha256()
    )));

    inventoryTableView.setItems(FXCollections.observableArrayList(rows));

    List<String> warnings = rows.isEmpty()
        ? List.of("No drivers detected. Add a JDBC driver JAR to ~/.liquibase-ui/drivers.")
        : snapshot.drivers().stream()
            .filter(driver -> !driver.valid() || driver.warning() != null)
            .map(driver -> driver.warning() == null ? "Unknown driver warning." : driver.warning())
            .toList();
    if (warnings.isEmpty()) {
      missingDriverBannerLabel.setVisible(false);
      missingDriverBannerLabel.setManaged(false);
      missingDriverBannerLabel.setText("");
      return;
    }

    missingDriverBannerLabel.setText(String.join("\n", warnings));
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
