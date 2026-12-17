package io.github.liquibaseui.app.security;

import com.vaadin.flow.spring.security.VaadinSecurityConfigurer;
import io.github.liquibaseui.app.view.login.LoginView;
import io.github.liquibaseui.core.service.UserAccountService;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Spring Security for the Vaadin server (docs/v7/TECH.md §5.1, ADR-029).
 *
 * <ul>
 *   <li>Form login at the {@code login} route; logout returns there and invalidates the HTTP and
 *       Vaadin sessions (Vaadin logout handlers).</li>
 *   <li>{@code /actuator/health}, the app stylesheets ({@code /styles/**}) and the brand images
 *       ({@code /brand/**}) are anonymous; everything else requires authentication, and Vaadin's
 *       navigation access control enforces {@code @AnonymousAllowed}/{@code @PermitAll}/
 *       {@code @RolesAllowed} on views.</li>
 *   <li>Session fixation protection: the session id changes on login.</li>
 *   <li>CSRF: Vaadin's own protection, as configured by {@link VaadinSecurityConfigurer}.</li>
 *   <li>The only authentication path is {@link UserAccountAuthenticationProvider} (throttling and
 *       lockout); Spring Boot's generated default user is never created.</li>
 * </ul>
 */
@Configuration(proxyBeanMethods = false)
@EnableWebSecurity
public class SecurityConfiguration {

  public static final String LOGIN_URL = "/login";
  /**
   * Anonymous paths. The app stylesheets (under {@code META-INF/resources/styles/}) must be public:
   * {@link VaadinSecurityConfigurer} only permits {@code /styles.css} and the Aura and Lumo theme
   * files, and denies every other path, which left the liquibase-ui tokens and classes unloaded.
   * The brand images (under {@code META-INF/resources/brand/}) are public for the same reason: the
   * login and setup pages and the favicon load them before anyone signs in.
   */
  static final String[] ANONYMOUS_ENDPOINTS =
      {"/actuator/health", "/actuator/health/**", "/styles/**", "/brand/**"};

  @Bean
  public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
    http.authorizeHttpRequests(requests -> requests.requestMatchers(ANONYMOUS_ENDPOINTS).permitAll());
    http.sessionManagement(sessions -> sessions.sessionFixation(fixation -> fixation.changeSessionId()));
    http.with(VaadinSecurityConfigurer.vaadin(), vaadin -> vaadin.loginView(LoginView.class, LOGIN_URL));
    return http.build();
  }

  @Bean
  public UserAccountAuthenticationProvider userAccountAuthenticationProvider(
      UserAccountService userAccountService,
      Clock clock
  ) {
    return new UserAccountAuthenticationProvider(
        userAccountService,
        new UserAccountDetailsService(userAccountService, clock)
    );
  }
}
