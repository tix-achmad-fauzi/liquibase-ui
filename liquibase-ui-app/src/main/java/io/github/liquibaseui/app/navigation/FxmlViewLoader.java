package io.github.liquibaseui.app.navigation;

import java.io.IOException;
import java.net.URL;
import java.util.Objects;
import java.util.ResourceBundle;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import org.springframework.context.ApplicationContext;
import org.springframework.stereotype.Component;

@Component
public class FxmlViewLoader {

  private final ApplicationContext applicationContext;
  private final ResourceBundle messages;

  public FxmlViewLoader(ApplicationContext applicationContext, ResourceBundle messages) {
    this.applicationContext = applicationContext;
    this.messages = messages;
  }

  public Node load(String fileName) {
    URL resource = getClass().getResource("/fxml/" + fileName);
    Objects.requireNonNull(resource, "Missing FXML resource: " + fileName);

    FXMLLoader loader = new FXMLLoader(resource, messages);
    loader.setControllerFactory(applicationContext::getBean);
    try {
      return loader.load();
    } catch (IOException exception) {
      throw new IllegalStateException("Failed to load FXML: " + fileName, exception);
    }
  }
}
