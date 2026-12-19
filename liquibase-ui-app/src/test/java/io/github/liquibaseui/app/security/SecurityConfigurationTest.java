package io.github.liquibaseui.app.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.ThrowableProxyUtil;
import ch.qos.logback.core.read.ListAppender;
import io.github.liquibaseui.app.TestServerDirectories;
import io.github.liquibaseui.app.bootstrap.AppShell;
import io.github.liquibaseui.app.ui.BrandLogo;
import io.github.liquibaseui.app.bootstrap.LiquibaseUiApplication;
import io.github.liquibaseui.core.domain.user.Role;
import io.github.liquibaseui.core.domain.user.UserAccount;
import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.error.ErrorCode;
import io.github.liquibaseui.core.port.UserAccountRepository;
import io.github.liquibaseui.core.service.UserAccountService;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.web.access.WebInvocationPrivilegeEvaluator;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

@SpringBootTest(classes = LiquibaseUiApplication.class)
class SecurityConfigurationTest {

  private static final TestServerDirectories DIRECTORIES = TestServerDirectories.create("lbui-security");
  private static final String ADMIN = "admin";
  private static final String ADMIN_PASSWORD = "admin-password-1";
  private static final String OPERATOR_PASSWORD = "operator-password-1";

  @Autowired
  private WebApplicationContext context;
  @Autowired
  private UserAccountService userAccountService;
  @Autowired
  private UserAccountRepository userAccountRepository;
  @Autowired
  private FirstAdminSetupGuard setupGuard;
  @Autowired
  private List<AuthenticationProvider> authenticationProviders;
  @Autowired
  private WebInvocationPrivilegeEvaluator privilegeEvaluator;

  private MockMvc mvc;

  @DynamicPropertySource
  static void serverDirectories(DynamicPropertyRegistry registry) {
    DIRECTORIES.register(registry);
  }

  @BeforeEach
  void setUp() {
    mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    if (setupGuard.isSetupOpen()) {
      setupGuard.createFirstAdmin(ADMIN, ADMIN_PASSWORD.toCharArray());
    }
  }

  @Test
  void anonymousRequest_toApplication_redirectsToLogin() throws Exception {
    mvc.perform(get("/"))
        .andExpect(status().is3xxRedirection())
        .andExpect(header().string("Location", endsWith(SecurityConfiguration.LOGIN_URL)));
    mvc.perform(get("/settings"))
        .andExpect(status().is3xxRedirection())
        .andExpect(header().string("Location", endsWith(SecurityConfiguration.LOGIN_URL)));
  }

  @Test
  void anonymousRequest_toHealth_isAllowedWithoutDetails() throws Exception {
    mvc.perform(get("/actuator/health"))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("\"status\":\"UP\"")))
        .andExpect(content().string(not(containsString("components"))));
  }

  @Test
  void anonymousRequest_toAppStylesheet_isAllowed() {
    // VaadinSecurityConfigurer denies unlisted paths; without the permit the browser got a 403 and
    // the app rendered without its stylesheet. MockMvc cannot serve the file, so ask the chain.
    AnonymousAuthenticationToken anonymous = new AnonymousAuthenticationToken(
        "key", "anonymousUser", AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS"));

    assertThat(privilegeEvaluator.isAllowed("/" + AppShell.APP_STYLESHEET, anonymous)).isTrue();
    assertThat(privilegeEvaluator.isAllowed("/" + BrandLogo.LOGO, anonymous)).as("login page logo").isTrue();
    assertThat(privilegeEvaluator.isAllowed("/" + BrandLogo.LOGO_DARK, anonymous)).isTrue();
    assertThat(privilegeEvaluator.isAllowed("/" + BrandLogo.MARK, anonymous)).as("sign-in mark").isTrue();
    assertThat(privilegeEvaluator.isAllowed("/" + BrandLogo.MARK_DARK, anonymous)).isTrue();
    assertThat(privilegeEvaluator.isAllowed("/" + BrandLogo.FAVICON, anonymous)).as("favicon").isTrue();
    assertThat(privilegeEvaluator.isAllowed("/settings", anonymous)).as("views stay protected").isFalse();
  }

  @Test
  void anonymousRequest_toOtherActuatorEndpoints_redirectsToLogin() throws Exception {
    for (String endpoint : List.of("/actuator", "/actuator/env", "/actuator/beans", "/actuator/info")) {
      mvc.perform(get(endpoint))
          .andExpect(status().is3xxRedirection())
          .andExpect(header().string("Location", endsWith(SecurityConfiguration.LOGIN_URL)));
    }
  }

  @Test
  void formLogin_withValidCredentials_authenticatesWithMappedRole() throws Exception {
    mvc.perform(formLogin(SecurityConfiguration.LOGIN_URL).user(ADMIN).password(ADMIN_PASSWORD))
        .andExpect(authenticated().withUsername(ADMIN).withRoles(SecurityRoles.ADMIN));

    String operator = newOperator();
    mvc.perform(formLogin(SecurityConfiguration.LOGIN_URL).user(operator).password(OPERATOR_PASSWORD))
        .andExpect(authenticated().withUsername(operator).withRoles(SecurityRoles.OPERATOR));
  }

  @Test
  void formLogin_withWrongPasswordOrUnknownUser_failsGenerically() throws Exception {
    String operator = newOperator();

    mvc.perform(formLogin(SecurityConfiguration.LOGIN_URL).user(operator).password("wrong-password-1"))
        .andExpect(unauthenticated())
        .andExpect(redirectedUrl(SecurityConfiguration.LOGIN_URL + "?error"));
    mvc.perform(formLogin(SecurityConfiguration.LOGIN_URL).user("nobody").password("wrong-password-1"))
        .andExpect(unauthenticated())
        .andExpect(redirectedUrl(SecurityConfiguration.LOGIN_URL + "?error"));
    assertThat(userAccountService.findByUsername(operator).orElseThrow().failedLoginCount()).isEqualTo(1);
  }

  @Test
  void formLogin_whenAccountLockedThrottledOrDisabled_failsLikeBadCredentials() throws Exception {
    Instant now = Instant.now();
    String locked = newOperator();
    update(locked, account -> account.withLoginFailures(10, now, UserAccount.LOCKED_UNTIL_ADMIN_UNLOCK));
    String throttled = newOperator();
    update(throttled, account -> account.withLoginFailures(8, now, null));
    String disabled = newOperator();
    update(disabled, account -> account.withEnabled(false));

    for (String username : List.of(locked, throttled, disabled)) {
      mvc.perform(formLogin(SecurityConfiguration.LOGIN_URL).user(username).password(OPERATOR_PASSWORD))
          .andExpect(unauthenticated())
          .andExpect(redirectedUrl(SecurityConfiguration.LOGIN_URL + "?error"));
    }
    assertThat(userAccountService.findByUsername(throttled).orElseThrow().failedLoginCount())
        .as("throttled attempts are rejected without counting").isEqualTo(8);
  }

  @Test
  void provider_rejectsEveryFailureWithTheSameGenericMessage() {
    UserAccountAuthenticationProvider provider = authenticationProviders.stream()
        .filter(UserAccountAuthenticationProvider.class::isInstance)
        .map(UserAccountAuthenticationProvider.class::cast)
        .findFirst()
        .orElseThrow();
    String locked = newOperator();
    update(locked, account -> account.withLoginFailures(10, Instant.now(), UserAccount.LOCKED_UNTIL_ADMIN_UNLOCK));

    for (String username : List.of("nobody", locked)) {
      assertThatThrownBy(() -> provider.authenticate(
          UsernamePasswordAuthenticationToken.unauthenticated(username, OPERATOR_PASSWORD)))
          .isInstanceOf(BadCredentialsException.class)
          .hasMessage(UserAccountAuthenticationProvider.GENERIC_FAILURE);
    }
  }

  @Test
  void formLogin_changesSessionId() throws Exception {
    MockHttpSession session = new MockHttpSession();
    String before = session.getId();

    MvcResult result = mvc.perform(post(SecurityConfiguration.LOGIN_URL)
            .param("username", ADMIN)
            .param("password", ADMIN_PASSWORD)
            .with(csrf())
            .with(request -> {
              // as if the browser sent the session cookie; Spring only rotates a requested session
              request.setRequestedSessionId(before);
              request.setRequestedSessionIdValid(true);
              return request;
            })
            .session(session))
        .andExpect(authenticated())
        .andReturn();

    assertThat(result.getRequest().getSession(false)).isNotNull();
    assertThat(result.getRequest().getSession(false).getId()).isNotEqualTo(before);
  }

  @Test
  void setup_isDeniedOnceAUserExists() {
    assertThat(setupGuard.isSetupOpen()).isFalse();
    char[] password = "mallory-password-1".toCharArray();

    assertThatThrownBy(() -> setupGuard.createFirstAdmin("mallory", password))
        .isInstanceOf(CoreException.class)
        .extracting(failure -> ((CoreException) failure).getCode())
        .isEqualTo(ErrorCode.SETUP_ALREADY_COMPLETED);
    assertThat(password).containsOnly('\0');
    assertThat(userAccountService.findByUsername("mallory")).isEmpty();
  }

  @Test
  void context_hasNoUserDetailsServiceBeanAndOnlyTheThrottlingProvider() {
    assertThat(context.getBeanNamesForType(UserDetailsService.class)).isEmpty();
    assertThat(authenticationProviders).singleElement().isInstanceOf(UserAccountAuthenticationProvider.class);
  }

  @Test
  void loginAttempts_neverLogPlaintextPasswords() throws Exception {
    Logger root = (Logger) LoggerFactory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME);
    ListAppender<ILoggingEvent> appender = new ListAppender<>();
    appender.start();
    root.addAppender(appender);
    String operator = newOperator();
    String wrongPassword = "wrong-secret-" + UUID.randomUUID();
    try {
      mvc.perform(formLogin(SecurityConfiguration.LOGIN_URL).user(operator).password(wrongPassword));
      mvc.perform(formLogin(SecurityConfiguration.LOGIN_URL).user("nobody").password(wrongPassword));
      mvc.perform(formLogin(SecurityConfiguration.LOGIN_URL).user(operator).password(OPERATOR_PASSWORD));
    } finally {
      root.detachAppender(appender);
    }

    assertThat(appender.list)
        .extracting(ILoggingEvent::getFormattedMessage)
        .anyMatch(message -> message.contains("Login failed for user " + operator))
        .anyMatch(message -> message.contains("Login succeeded for user " + operator));
    for (ILoggingEvent event : appender.list) {
      String text = event.getFormattedMessage()
          + (event.getThrowableProxy() == null ? "" : ThrowableProxyUtil.asString(event.getThrowableProxy()));
      assertThat(text).doesNotContain(wrongPassword).doesNotContain(OPERATOR_PASSWORD);
    }
  }

  private String newOperator() {
    UserAccount admin = userAccountService.findByUsername(ADMIN).orElseThrow();
    String username = "op-" + UUID.randomUUID().toString().substring(0, 8);
    userAccountService.createUser(admin.id(), username, OPERATOR_PASSWORD.toCharArray(), Role.OPERATOR);
    return username;
  }

  private void update(String username, java.util.function.UnaryOperator<UserAccount> change) {
    userAccountRepository.update(change.apply(userAccountService.findByUsername(username).orElseThrow()));
  }
}
