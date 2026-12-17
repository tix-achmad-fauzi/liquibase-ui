package io.github.liquibaseui.app.security;

import io.github.liquibaseui.core.domain.user.Role;
import java.util.Objects;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

/**
 * Role names for {@code @RolesAllowed} and the core {@link Role} → Spring authority mapping
 * ({@code ADMIN → ROLE_ADMIN}, {@code OPERATOR → ROLE_OPERATOR}; no hierarchy, docs/v7/TECH.md §5.1).
 */
public final class SecurityRoles {

  public static final String ADMIN = "ADMIN";
  public static final String OPERATOR = "OPERATOR";
  private static final String ROLE_PREFIX = "ROLE_";

  private SecurityRoles() {
  }

  public static GrantedAuthority authority(Role role) {
    Objects.requireNonNull(role, "role is required");
    return new SimpleGrantedAuthority(ROLE_PREFIX + role.name());
  }
}
