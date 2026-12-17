package io.github.liquibaseui.app.ui;

import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.data.value.ValueChangeMode;
import io.github.liquibaseui.app.presentation.ExecutionGate;
import java.util.Objects;
import java.util.function.Consumer;

/** The gate-override reason field of the preview panel: length limits come from {@link ExecutionGate}. */
class OverrideReasonField extends TextArea {

  OverrideReasonField(Consumer<String> onChange) {
    Objects.requireNonNull(onChange, "onChange is required");
    setId("preview-override-reason");
    setLabel(getTranslation("preview.overrideReason"));
    setHelperText(getTranslation("preview.overrideReason.helper",
        String.valueOf(ExecutionGate.MIN_OVERRIDE_REASON_LENGTH),
        String.valueOf(ExecutionGate.MAX_OVERRIDE_REASON_LENGTH)));
    setMaxLength(ExecutionGate.MAX_OVERRIDE_REASON_LENGTH);
    setValueChangeMode(ValueChangeMode.EAGER);
    setWidthFull();
    setVisible(false);
    addValueChangeListener(event -> onChange.accept(event.getValue()));
  }
}
