package io.github.liquibaseui.app.view.connections;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.textfield.IntegerField;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.binder.Binder;
import com.vaadin.flow.data.binder.Setter;
import com.vaadin.flow.function.ValueProvider;
import java.util.function.BooleanSupplier;

/** Field factories and conditional-required bindings shared by the connection form's sections. */
final class FormBinding {

  private static final int MAX_PORT = 65_535;

  private final Binder<ConnectionDraft> binder;
  private final Component owner;

  FormBinding(Binder<ConnectionDraft> binder, Component owner) {
    this.binder = binder;
    this.owner = owner;
  }

  Binder<ConnectionDraft> binder() {
    return binder;
  }

  /** Translates for the owning component's locale. */
  String translate(String key, Object... params) {
    return owner.getTranslation(key, params);
  }

  String required() {
    return translate("connections.form.required");
  }

  TextField textField(String key) {
    TextField field = new TextField(translate("connections.form." + key));
    field.setId("connection-" + key);
    return field;
  }

  IntegerField integerField(String key) {
    IntegerField field = new IntegerField(translate("connections.form." + key));
    field.setId("connection-" + key);
    return field;
  }

  void requiredWhen(
      TextField field,
      BooleanSupplier active,
      ValueProvider<ConnectionDraft, String> getter,
      Setter<ConnectionDraft, String> setter
  ) {
    binder.forField(field)
        .withValidator(value -> !active.getAsBoolean() || (value != null && !value.isBlank()), required())
        .bind(getter, setter);
  }

  void portWhen(
      IntegerField field,
      BooleanSupplier active,
      boolean required,
      ValueProvider<ConnectionDraft, Integer> getter,
      Setter<ConnectionDraft, Integer> setter
  ) {
    binder.forField(field)
        .withValidator(value -> !active.getAsBoolean() || !required || value != null, required())
        .withValidator(value -> !active.getAsBoolean() || value == null || (value >= 1 && value <= MAX_PORT),
            translate("connections.form.portRange"))
        .bind(getter, setter);
  }
}
