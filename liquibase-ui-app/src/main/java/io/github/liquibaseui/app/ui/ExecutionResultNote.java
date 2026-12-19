package io.github.liquibaseui.app.ui;

import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.html.Div;

/**
 * The outcome shown under the preview/execute buttons as a success or error {@link Banner}; hidden
 * until something ran. The banner carries id {@code preview-result} and {@code data-outcome}.
 */
class ExecutionResultNote extends Composite<Div> {

  ExecutionResultNote() {
    getContent().setVisible(false);
  }

  void show(String text, boolean success) {
    Banner banner = new Banner(success ? Banner.Kind.SUCCESS : Banner.Kind.ERROR, text);
    banner.setId("preview-result");
    banner.getElement().setAttribute("data-outcome", success ? "success" : "failure");
    getContent().removeAll();
    getContent().add(banner);
    getContent().setVisible(true);
  }

  void hide() {
    getContent().removeAll();
    getContent().setVisible(false);
  }
}
