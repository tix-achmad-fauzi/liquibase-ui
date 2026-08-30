package io.github.liquibaseui.core.port;

import java.time.Instant;

public interface ClockPort {

  Instant now();
}
