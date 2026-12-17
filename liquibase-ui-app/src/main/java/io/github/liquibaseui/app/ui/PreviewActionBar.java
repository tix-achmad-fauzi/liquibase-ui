package io.github.liquibaseui.app.ui;

import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import java.util.Objects;

/** The design's button pair: Preview as the primary outline, Execute as the filled primary. */
class PreviewActionBar extends Composite<HorizontalLayout> {

  private final Button preview = new Button();
  private final Button execute = new Button();

  PreviewActionBar(Runnable onPreview, Runnable onExecute) {
    preview.setId("preview-run");
    preview.setText(getTranslation("preview.preview"));
    preview.setIcon(VaadinIcon.EYE.create());
    preview.addClassName("lbui-button--primary-outline");
    preview.addClickListener(event -> onPreview.run());
    execute.setId("preview-execute");
    execute.setText(getTranslation("preview.execute"));
    execute.addThemeVariants(ButtonVariant.PRIMARY);
    execute.addClickListener(event -> onExecute.run());
    getContent().addClassName("lbui-preview-actions");
    getContent().add(preview, execute);
  }

  void setExecuteText(String text) {
    execute.setText(Objects.requireNonNull(text, "text is required"));
  }

  void update(boolean previewEnabled, boolean executeEnabled) {
    preview.setEnabled(previewEnabled);
    execute.setEnabled(executeEnabled);
  }
}
