package io.github.liquibaseui.app.security;

import io.github.liquibaseui.core.domain.user.UserAccount;
import io.github.liquibaseui.core.service.UserAccountService;
import java.time.Clock;
import java.util.List;
import java.util.Objects;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

/**
 * {@link UserDetailsService} backed by {@link UserAccountService} (docs/v7/TECH.md §5.4).
 *
 * <p>Deliberately not a Spring bean: password checks, throttling and lockout run in
 * {@link UserAccountAuthenticationProvider}, and a {@code UserDetailsService} bean would make Spring
 * Security build a second, unthrottled {@code DaoAuthenticationProvider}.
 */
public class UserAccountDetailsService implements UserDetailsService {

  private final UserAccountService userAccountService;
  private final Clock clock;

  public UserAccountDetailsService(UserAccountService userAccountService, Clock clock) {
    this.userAccountService = Objects.requireNonNull(userAccountService, "userAccountService is required");
    this.clock = Objects.requireNonNull(clock, "clock is required");
  }

  /** Returns the stored Argon2id hash as the password, per the {@code UserDetailsService} contract. */
  @Override
  public UserDetails loadUserByUsername(String username) {
    UserAccount account = userAccountService.findByUsername(username)
        .orElseThrow(() -> new UsernameNotFoundException("Unknown user"));
    return toUserDetails(account, account.passwordHash());
  }

  /** Principal kept in the authenticated session: no password or hash. */
  public UserDetails principal(UserAccount account) {
    return toUserDetails(account, "");
  }

  private UserDetails toUserDetails(UserAccount account, String password) {
    return User.withUsername(account.username())
        .password(password)
        .authorities(List.of(SecurityRoles.authority(account.role())))
        .disabled(!account.enabled())
        .accountLocked(account.isLockedAt(clock.instant()))
        .build();
  }
}
