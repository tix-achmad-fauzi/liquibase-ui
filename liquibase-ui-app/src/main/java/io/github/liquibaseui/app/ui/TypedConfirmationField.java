package io.github.liquibaseui.app.ui;

import com.vaadin.flow.component.textfield.Autocomplete;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.value.ValueChangeMode;
import java.util.Objects;

/**
 * Typed confirmation for protected environments (AC13, AC16): the user types the exact connection
 * name before a mutating action. Matching is exact (case-sensitive, no trimming), as in
 * {@code ExecutionGate}. The field is never pre-filled, and setting a new expected name clears it.
 */
public class TypedConfirmationField extends TextField {

  private String expected = "";

  public TypedConfirmationField() {
    addClassName("lbui-typed-confirm");
    setLabel(getTranslation("preview.confirmation.label"));
    setValueChangeMode(ValueChangeMode.EAGER);
    setAutocomplete(Autocomplete.OFF);
    setWidthFull();
  }

  /** The name to type; clears what was typed for a previous name. */
  public void setExpected(String connectionName) {
    expected = Objects.requireNonNull(connectionName, "connectionName is required");
    setHelperText(getTranslation("preview.confirmation.helper", connectionName));
    clear();
  }

  public String getExpected() {
    return expected;
  }

  /** True when a name is expected and the typed text equals it exactly. */
  public boolean isConfirmed() {
    return !expected.isEmpty() && expected.equals(getValue());
  }
}
