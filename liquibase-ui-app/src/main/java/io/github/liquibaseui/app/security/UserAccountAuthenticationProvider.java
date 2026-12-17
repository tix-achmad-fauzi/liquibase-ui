package io.github.liquibaseui.app.security;

import io.github.liquibaseui.core.domain.user.LoginDecision;
import io.github.liquibaseui.core.domain.user.UserAccount;
import io.github.liquibaseui.core.service.UserAccountService;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.InternalAuthenticationServiceException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.userdetails.UserDetails;

/**
 * Form-login authentication over {@link UserAccountService#authenticate} (docs/v7/TECH.md §5.4):
 * constant-cost password check for unknown users, throttling and lockout, and one generic failure
 * for every rejection, so the login page never reveals whether an account exists, is disabled,
 * locked or throttled. Request threads never sleep.
 *
 * <p>Rejections are logged with the username and outcome only; passwords are never logged.
 */
public class UserAccountAuthenticationProvider implements AuthenticationProvider {

  /** The only failure message; the login view shows its own i18n text regardless. */
  public static final String GENERIC_FAILURE = "Invalid username or password";

  private static final Logger LOG = LoggerFactory.getLogger(UserAccountAuthenticationProvider.class);
  private static final String UNPRINTABLE_USERNAME = "<invalid>";

  private final UserAccountService userAccountService;
  private final UserAccountDetailsService userDetailsService;

  public UserAccountAuthenticationProvider(
      UserAccountService userAccountService,
      UserAccountDetailsService userDetailsService
  ) {
    this.userAccountService = Objects.requireNonNull(userAccountService, "userAccountService is required");
    this.userDetailsService = Objects.requireNonNull(userDetailsService, "userDetailsService is required");
  }

  @Override
  public Authentication authenticate(Authentication authentication) throws AuthenticationException {
    String username = authentication.getName();
    Object credentials = authentication.getCredentials();
    char[] password = credentials == null ? new char[0] : credentials.toString().toCharArray();
    LoginDecision decision;
    try {
      decision = userAccountService.authenticate(username, password);
    } catch (RuntimeException failure) {
      LOG.error("Login could not be processed for user {}", loggable(username), failure);
      throw new InternalAuthenticationServiceException(GENERIC_FAILURE, failure);
    }
    if (decision.allowed()) {
      UserAccount account = decision.account().orElseThrow();
      LOG.info("Login succeeded for user {}", account.username());
      UserDetails principal = userDetailsService.principal(account);
      UsernamePasswordAuthenticationToken result =
          UsernamePasswordAuthenticationToken.authenticated(principal, null, principal.getAuthorities());
      result.setDetails(authentication.getDetails());
      return result;
    }
    logRejection(username, decision);
    throw new BadCredentialsException(GENERIC_FAILURE);
  }

  @Override
  public boolean supports(Class<?> authentication) {
    return UsernamePasswordAuthenticationToken.class.isAssignableFrom(authentication);
  }

  private static void logRejection(String username, LoginDecision decision) {
    String name = loggable(username);
    switch (decision.outcome()) {
      case BAD_CREDENTIALS -> {
        UserAccount account = decision.account().orElseThrow();
        if (account.lockedUntil() != null) {
          LOG.warn("Account {} locked after {} consecutive failed logins (until {})", name,
              account.failedLoginCount(), account.requiresAdminUnlock() ? "ADMIN unlock" : account.lockedUntil());
        } else {
          LOG.info("Login failed for user {}: bad credentials ({} consecutive)", name, account.failedLoginCount());
        }
      }
      case LOCKED -> LOG.info("Login rejected for user {}: account locked (ACCOUNT_LOCKED)", name);
      case THROTTLED -> LOG.info("Login rejected for user {}: throttled until {}", name, decision.retryAt().orElse(null));
      case DISABLED -> LOG.info("Login rejected for user {}: account disabled", name);
      case UNKNOWN_USER -> LOG.info("Login rejected for user {}: unknown user", name);
      case ALLOWED -> throw new IllegalStateException("allowed decision is not a rejection");
    }
  }

  /** Only names that pass the username policy reach the log (no log injection, no stray secrets). */
  private static String loggable(String username) {
    String normalized = UserAccount.normalizeUsername(username);
    return UserAccount.USERNAME_PATTERN.matcher(normalized).matches() ? normalized : UNPRINTABLE_USERNAME;
  }
}
