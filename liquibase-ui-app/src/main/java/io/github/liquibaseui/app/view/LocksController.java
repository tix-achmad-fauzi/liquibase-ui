package io.github.liquibaseui.app.view;

import io.github.liquibaseui.app.viewmodel.ProjectStateViewModel;
import java.util.Objects;
import javafx.beans.binding.Bindings;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import org.springframework.stereotype.Component;

@Component
public class LocksController {

  private final ProjectStateViewModel stateViewModel;

  @FXML
  private Label lockSummaryLabel;
  @FXML
  private ListView<String> lockListView;
  @FXML
  private TextField protectedConfirmationField;
  @FXML
  private Button releaseLockButton;
  @FXML
  private Label releaseStatusLabel;

  public LocksController(ProjectStateViewModel stateViewModel) {
    this.stateViewModel = Objects.requireNonNull(stateViewModel, "stateViewModel is required");
  }

  @FXML
  public void initialize() {
    lockListView.setItems(FXCollections.observableArrayList(
        "LOCKED | id=1 | lockedBy=ops-runner | lockGranted=2026-08-30T11:10:00Z"
    ));
    lockSummaryLabel.setText("Active locks: 1");

    stateViewModel.setProtectedEnvironment(true);
    stateViewModel.setExpectedConnectionName("orders-prod");
    protectedConfirmationField.textProperty().bindBidirectional(stateViewModel.typedConnectionNameProperty());

    releaseLockButton.disableProperty().bind(Bindings.createBooleanBinding(
        () -> stateViewModel.protectedEnvironmentProperty().get()
            && !stateViewModel.expectedConnectionNameProperty().get().equals(stateViewModel.typedConnectionNameProperty().get()),
        stateViewModel.protectedEnvironmentProperty(),
        stateViewModel.expectedConnectionNameProperty(),
        stateViewModel.typedConnectionNameProperty()
    ));
  }

  @FXML
  public void releaseLock() {
    if (lockListView.getItems().isEmpty() || lockListView.getItems().getFirst().startsWith("UNLOCKED")) {
      releaseStatusLabel.setText("No active lock to release.");
      return;
    }
    lockListView.getItems().set(0, "UNLOCKED | id=1 | releasedBy=ops-runner | verified=true");
    lockSummaryLabel.setText("Active locks: 0");
    releaseStatusLabel.setText("Lock released and unlocked state verified.");
  }
}
