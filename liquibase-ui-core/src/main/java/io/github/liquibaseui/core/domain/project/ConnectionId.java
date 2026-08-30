package io.github.liquibaseui.core.domain.project;

import java.util.Objects;
import java.util.UUID;

public record ConnectionId(UUID value) {

  public ConnectionId {
    Objects.requireNonNull(value, "connection id is required");
  }

  public static ConnectionId random() {
    return new ConnectionId(UUID.randomUUID());
  }
}
