package io.github.liquibaseui.app.navigation;

import javafx.geometry.Insets;
import javafx.scene.control.Label;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.StackPane;
import org.springframework.stereotype.Component;

@Component
public class NavigationShell extends BorderPane {

  public NavigationShell() {
    setPadding(new Insets(12));
    showProjectStartView();
  }

  public void showProjectStartView() {
    setCenter(new StackPane(new Label("Open or initialize a Liquibase project to begin.")));
  }
}
