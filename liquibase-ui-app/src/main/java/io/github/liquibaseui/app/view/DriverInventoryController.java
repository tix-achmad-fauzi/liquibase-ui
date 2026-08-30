package io.github.liquibaseui.app.view;

import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.control.ListView;
import org.springframework.stereotype.Component;

@Component
public class DriverInventoryController {

  @FXML
  private ListView<String> driverListView;

  @FXML
  public void initialize() {
    ObservableList<String> initialRows = FXCollections.observableArrayList(
        "No drivers loaded yet"
    );
    driverListView.setItems(initialRows);
  }
}
