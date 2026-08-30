package io.github.liquibaseui.core.domain.changelog;

public enum ChangesetState {
  NOT_DEPLOYED,
  PENDING,
  DEPLOYED,
  FAILED,
  CHECKSUM_DRIFT,
  BLOCKED_BY_GATE
}
