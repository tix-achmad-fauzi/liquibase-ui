package io.github.liquibaseui.app.security;

import io.github.liquibaseui.core.port.OsUserProvider;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * Acting user for audit entries: the authenticated username from the Spring Security context, or
 * {@value #SYSTEM_USER} when no user is authenticated (startup and other server-initiated work).
 *
 * <p>Background work sees the submitting user because the worker executor propagates the security
 * context (see {@code ExecutionConfiguration}).
 */
@Component
public class AuthenticatedUserProvider implements OsUserProvider {

  public static final String SYSTEM_USER = "system";

  @Override
  public String currentUser() {
    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
    if (authentication == null
        || !authentication.isAuthenticated()
        || authentication instanceof AnonymousAuthenticationToken) {
      return SYSTEM_USER;
    }
    String name = authentication.getName();
    return name == null || name.isBlank() ? SYSTEM_USER : name;
  }
}
