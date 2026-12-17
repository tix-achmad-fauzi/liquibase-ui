package io.github.liquibaseui.core.domain.user;

/**
 * The two v7 roles (ADR-029). ADMIN manages connections, credentials, drivers, the vault and users;
 * OPERATOR previews and executes. Execution safety rules apply to both.
 */
public enum Role {
  ADMIN,
  OPERATOR
}
