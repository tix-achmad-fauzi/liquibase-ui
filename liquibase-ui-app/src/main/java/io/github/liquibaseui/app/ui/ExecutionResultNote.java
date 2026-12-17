package io.github.liquibaseui.app.ui;

import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.html.Paragraph;

/** The one-line outcome shown under the preview/execute buttons; hidden until something ran. */
class ExecutionResultNote extends Composite<Paragraph> {

  ExecutionResultNote() {
    getContent().setId("preview-result");
    getContent().setVisible(false);
  }

  void show(String text, boolean success) {
    getContent().setText(text);
    getContent().getElement().setAttribute("data-outcome", success ? "success" : "failure");
    getContent().setVisible(true);
  }

  void hide() {
    getContent().setVisible(false);
  }
}
