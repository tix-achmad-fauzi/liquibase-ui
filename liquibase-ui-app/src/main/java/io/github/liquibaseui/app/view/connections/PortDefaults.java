package io.github.liquibaseui.app.view.connections;

import com.vaadin.flow.component.textfield.IntegerField;
import io.github.liquibaseui.core.domain.project.EngineType;
import java.util.Objects;

/** Fills the port from an engine default; a port the user typed is never replaced. */
final class PortDefaults {

  private final IntegerField port;
  /** The port last filled in from an engine default. */
  private Integer defaulted;

  PortDefaults(IntegerField port) {
    this.port = port;
  }

  /** Remembers the draft's port as defaulted when it equals its engine's default. */
  void reset(ConnectionDraft draft) {
    defaulted = draft.getEngineType() != null
        && Objects.equals(draft.getPort(), draft.getEngineType().capabilities().defaultPort())
        ? draft.getPort()
        : null;
  }

  void applyIfFromClient(boolean fromClient, EngineType next) {
    if (fromClient) {
      apply(next);
    }
  }

  private void apply(EngineType next) {
    if (next == null || !next.capabilities().requiresHostAndPort()) {
      return;
    }
    if (port.getValue() == null || Objects.equals(port.getValue(), defaulted)) {
      defaulted = next.capabilities().defaultPort();
      port.setValue(defaulted);
    }
  }
}
