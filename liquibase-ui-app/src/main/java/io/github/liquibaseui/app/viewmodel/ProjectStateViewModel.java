package io.github.liquibaseui.app.viewmodel;

import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import org.springframework.stereotype.Component;

@Component
public class ProjectStateViewModel {

  private final StringProperty projectName = new SimpleStringProperty("No project loaded");
  private final StringProperty selectedConnection = new SimpleStringProperty("No connection selected");
  private final StringProperty status = new SimpleStringProperty("Idle");

  public StringProperty projectNameProperty() {
    return projectName;
  }

  public StringProperty selectedConnectionProperty() {
    return selectedConnection;
  }

  public StringProperty statusProperty() {
    return status;
  }

  public void setProjectName(String value) {
    projectName.set(value);
  }

  public void setSelectedConnection(String value) {
    selectedConnection.set(value);
  }

  public void setStatus(String value) {
    status.set(value);
  }
}
