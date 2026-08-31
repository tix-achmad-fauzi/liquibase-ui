package io.github.liquibaseui.core.service;

import io.github.liquibaseui.core.port.DriftDetectionPort;
import java.util.Objects;

public class DriftDetectionService {

  private final DriftDetectionPort driftDetectionPort;

  public DriftDetectionService(DriftDetectionPort driftDetectionPort) {
    this.driftDetectionPort = Objects.requireNonNull(driftDetectionPort, "driftDetectionPort is required");
  }

  public DriftDetectionPort.DriftReport detect(DriftDetectionPort.DriftRequest request) {
    Objects.requireNonNull(request, "request is required");
    return driftDetectionPort.detect(request);
  }
}
