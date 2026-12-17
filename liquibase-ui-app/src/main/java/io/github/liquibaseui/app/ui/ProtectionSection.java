package io.github.liquibaseui.app.ui;

import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * The two inputs that guard a mutating run: the typed connection name (protected environments) and
 * the gate-override reason. Both start hidden; the panel's {@code ExecutionGate} decides what counts.
 */
class ProtectionSection extends Composite<VerticalLayout> {

  private final TypedConfirmationField confirmation = new TypedConfirmationField();
  private final OverrideReasonField overrideReason;

  ProtectionSection(Consumer<String> onTyped, Consumer<String> onReason) {
    overrideReason = new OverrideReasonField(onReason);
    Objects.requireNonNull(onTyped, "onTyped is required");
    getContent().setPadding(false);
    getContent().setSpacing(false);
    confirmation.setId("preview-confirmation");
    confirmation.setVisible(false);
    confirmation.addValueChangeListener(event -> onTyped.accept(event.getValue()));
    getContent().add(confirmation, overrideReason);
  }

  /** Asks for the typed name when the environment is protected; clears what was typed. */
  void setTarget(String connectionName, boolean protectedEnvironment) {
    confirmation.setExpected(connectionName);
    confirmation.setVisible(protectedEnvironment);
  }

  void clearTarget() {
    confirmation.setVisible(false);
  }

  void setOverrideRequired(boolean required) {
    overrideReason.setVisible(required);
  }
}
