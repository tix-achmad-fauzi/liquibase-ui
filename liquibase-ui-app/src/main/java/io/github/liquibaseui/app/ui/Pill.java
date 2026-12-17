package io.github.liquibaseui.app.ui;

import com.vaadin.flow.component.html.Span;
import java.util.Objects;

/** A small label pill (rank, branch, protected, engine, count). Colors come from {@code lbui-pill}. */
public class Pill extends Span {

  /** The tint of a pill. */
  public enum Kind {
    NEUTRAL, WARNING, ERROR;

    String className() {
      return this == NEUTRAL ? null : "lbui-pill--" + name().toLowerCase(java.util.Locale.ROOT);
    }
  }

  public Pill(String text) {
    this(text, Kind.NEUTRAL);
  }

  public Pill(String text, Kind kind) {
    super(Objects.requireNonNull(text, "text is required"));
    addClassName("lbui-pill");
    setKind(kind);
  }

  public void setKind(Kind kind) {
    for (Kind other : Kind.values()) {
      if (other.className() != null) {
        removeClassName(other.className());
      }
    }
    if (Objects.requireNonNull(kind, "kind is required").className() != null) {
      addClassName(kind.className());
    }
  }
}
