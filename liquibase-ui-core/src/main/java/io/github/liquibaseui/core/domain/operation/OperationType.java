package io.github.liquibaseui.core.domain.operation;

public enum OperationType {
  UPDATE("DATABASECHANGELOG", "DATABASECHANGELOGLOCK"),
  DDL_UPDATE("DATABASECHANGELOG", "DATABASECHANGELOGLOCK"),
  DDL_PROMOTION("DATABASECHANGELOG", "DATABASECHANGELOGLOCK"),
  DML_UPDATE("DATABASECHANGELOG_DML", "DATABASECHANGELOGLOCK_DML"),
  ROLLBACK_TAG("DATABASECHANGELOG", "DATABASECHANGELOGLOCK"),
  ROLLBACK_COUNT("DATABASECHANGELOG", "DATABASECHANGELOGLOCK"),
  ROLLBACK_DATE("DATABASECHANGELOG", "DATABASECHANGELOGLOCK"),
  RELEASE_LOCK("DATABASECHANGELOG", "DATABASECHANGELOGLOCK");

  private final String trackingTable;
  private final String lockTable;

  OperationType(String trackingTable, String lockTable) {
    this.trackingTable = trackingTable;
    this.lockTable = lockTable;
  }

  public String trackingTable() {
    return trackingTable;
  }

  public String lockTable() {
    return lockTable;
  }

  public boolean dml() {
    return this == DML_UPDATE;
  }

  public boolean rollback() {
    return this == ROLLBACK_TAG || this == ROLLBACK_COUNT || this == ROLLBACK_DATE;
  }

  public boolean requiresPreviewConfirmation() {
    return this != RELEASE_LOCK;
  }
}
