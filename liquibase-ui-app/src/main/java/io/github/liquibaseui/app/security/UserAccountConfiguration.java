package io.github.liquibaseui.app.security;

import io.github.liquibaseui.app.config.LiquibaseUiProperties;
import io.github.liquibaseui.core.domain.user.LoginPolicy;
import io.github.liquibaseui.core.port.ClockPort;
import io.github.liquibaseui.core.port.PasswordHasher;
import io.github.liquibaseui.core.port.UserAccountRepository;
import io.github.liquibaseui.core.service.UserAccountService;
import io.github.liquibaseui.store.user.Argon2PasswordHasher;
import io.github.liquibaseui.store.user.H2UserAccountRepository;
import java.nio.file.Path;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Local users: H2 store in {@code <data-dir>/users.mv.db}, Argon2id hashing and login policy. */
@Configuration(proxyBeanMethods = false)
public class UserAccountConfiguration {

  static final String USERS_DATABASE_FILE = "users.mv.db";

  @Bean
  public UserAccountRepository userAccountRepository(Path dataDirectory) {
    return new H2UserAccountRepository(dataDirectory.resolve(USERS_DATABASE_FILE));
  }

  @Bean
  public PasswordHasher passwordHasher() {
    return new Argon2PasswordHasher();
  }

  @Bean
  public LoginPolicy loginPolicy(LiquibaseUiProperties properties) {
    LiquibaseUiProperties.Login login = properties.login();
    return new LoginPolicy(
        login.delayAfterFailures(),
        login.maxDelay(),
        login.lockAfterFailures(),
        login.lastAdminLockDuration()
    );
  }

  @Bean
  public UserAccountService userAccountService(
      UserAccountRepository userAccountRepository,
      PasswordHasher passwordHasher,
      ClockPort clockPort,
      LoginPolicy loginPolicy
  ) {
    return new UserAccountService(userAccountRepository, passwordHasher, clockPort, loginPolicy);
  }
}
