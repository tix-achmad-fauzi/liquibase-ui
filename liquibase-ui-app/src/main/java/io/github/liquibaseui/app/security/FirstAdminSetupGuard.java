package io.github.liquibaseui.app.security;

import io.github.liquibaseui.core.domain.user.UserAccount;
import io.github.liquibaseui.core.service.UserAccountService;
import java.util.Objects;
import org.springframework.stereotype.Component;

/**
 * Server-side gate for first-ADMIN setup (docs/v7/TECH.md §5.3). Setup is open only while no user
 * exists; {@link #createFirstAdmin} re-checks through {@link UserAccountService}, whose repository
 * insert is atomic, so a stale or forged setup request cannot add a second ADMIN.
 */
@Component
public class FirstAdminSetupGuard {

  private final UserAccountService userAccountService;

  public FirstAdminSetupGuard(UserAccountService userAccountService) {
    this.userAccountService = Objects.requireNonNull(userAccountService, "userAccountService is required");
  }

  public boolean isSetupOpen() {
    return userAccountService.isSetupOpen();
  }

  /**
   * @throws io.github.liquibaseui.core.error.CoreException {@code SETUP_ALREADY_COMPLETED},
   *     {@code USERNAME_INVALID} or {@code PASSWORD_POLICY_VIOLATION}; {@code password} is wiped
   */
  public UserAccount createFirstAdmin(String username, char[] password) {
    return userAccountService.createFirstAdmin(username, password);
  }
}
