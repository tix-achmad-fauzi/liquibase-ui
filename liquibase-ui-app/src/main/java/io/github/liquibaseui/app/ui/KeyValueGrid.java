package io.github.liquibaseui.app.ui;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import java.util.Objects;

/**
 * Read-only label/value cells (connection detail, audit detail, cell detail). It takes display
 * strings only: pass presentation values, never a credential. Columns are set in CSS
 * ({@code lbui-kv}); the default is two.
 */
public class KeyValueGrid extends Composite<Div> {

  public KeyValueGrid() {
    getContent().addClassName("lbui-kv");
  }

  /** Adds a text value. A blank value renders as an em dash. */
  public KeyValueGrid add(String label, String value) {
    Span text = new Span(value == null || value.isBlank() ? "—" : value);
    return add(label, text);
  }

  /** Adds a component value (a chip, a mono span). */
  public KeyValueGrid add(String label, Component value) {
    Span key = new Span(Objects.requireNonNull(label, "label is required"));
    key.addClassName("lbui-kv-label");
    Div cell = new Div(key, Objects.requireNonNull(value, "value is required"));
    cell.addClassName("lbui-kv-cell");
    getContent().add(cell);
    return this;
  }

  public void removeAll() {
    getContent().removeAll();
  }
}
