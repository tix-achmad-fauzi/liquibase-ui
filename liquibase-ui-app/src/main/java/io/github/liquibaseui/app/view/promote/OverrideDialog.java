package io.github.liquibaseui.app.view.promote;

import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.textfield.TextArea;
import io.github.liquibaseui.app.presentation.ExecutionGate;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Asks for the mandatory override reason before a blocked gate is bypassed (AC14). A reason outside
 * {@value ExecutionGate#MIN_OVERRIDE_REASON_LENGTH}–{@value ExecutionGate#MAX_OVERRIDE_REASON_LENGTH}
 * characters (trimmed) is rejected in place and the dialog stays open; the same bounds are enforced
 * again by {@code PromotionGateService} and {@code ExecutionService}, and the reason is audited.
 */
class OverrideDialog extends Dialog {

  private final TextArea reason = new TextArea();
  private final Consumer<String> onConfirm;

  OverrideDialog(String targetName, Consumer<String> onConfirm) {
    this.onConfirm = Objects.requireNonNull(onConfirm, "onConfirm is required");
    setId("promote-override-dialog");
    setHeaderTitle(getTranslation("promote.override.title"));
    Paragraph text = new Paragraph(getTranslation("promote.override.text", targetName));
    reason.setId("promote-override-reason");
    reason.setLabel(getTranslation("promote.override.reason"));
    reason.setHelperText(getTranslation("preview.overrideReason.helper",
        String.valueOf(ExecutionGate.MIN_OVERRIDE_REASON_LENGTH),
        String.valueOf(ExecutionGate.MAX_OVERRIDE_REASON_LENGTH)));
    reason.setMaxLength(ExecutionGate.MAX_OVERRIDE_REASON_LENGTH);
    reason.setWidthFull();
    add(text, reason);
    setWidth("min(36rem, 90vw)");

    Button cancel = new Button(getTranslation("promote.override.cancel"), event -> close());
    cancel.setId("promote-override-cancel");
    cancel.addThemeVariants(ButtonVariant.AURA_TERTIARY);
    Button confirm = new Button(getTranslation("promote.override.confirm"), event -> confirm());
    confirm.setId("promote-override-confirm");
    confirm.addThemeVariants(ButtonVariant.PRIMARY, ButtonVariant.ERROR);
    getFooter().add(cancel, confirm);
  }

  private void confirm() {
    String value = reason.getValue() == null ? "" : reason.getValue().trim();
    if (!ExecutionGate.initial().withOverrideReason(value).overrideReasonValid()) {
      reason.setInvalid(true);
      reason.setErrorMessage(getTranslation("promote.override.invalid",
          String.valueOf(ExecutionGate.MIN_OVERRIDE_REASON_LENGTH),
          String.valueOf(ExecutionGate.MAX_OVERRIDE_REASON_LENGTH)));
      return;
    }
    close();
    onConfirm.accept(value);
  }
}
