package io.github.liquibaseui.app.view.setup;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.vaadin.browserless.SpringBrowserlessTest;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.html.H1;
import com.vaadin.flow.component.textfield.PasswordField;
import com.vaadin.flow.component.textfield.TextField;
import io.github.liquibaseui.app.TestServerDirectories;
import io.github.liquibaseui.app.bootstrap.LiquibaseUiApplication;
import io.github.liquibaseui.app.security.FirstAdminSetupGuard;
import io.github.liquibaseui.app.view.login.LoginView;
import io.github.liquibaseui.core.domain.user.Role;
import io.github.liquibaseui.core.domain.user.UserAccount;
import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.error.ErrorCode;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest(classes = LiquibaseUiApplication.class)
class SetupViewTest extends SpringBrowserlessTest {

  private static final TestServerDirectories DIRECTORIES = TestServerDirectories.create("lbui-setup-view");
  private static final String PASSWORD = "admin-password-1";

  @MockitoBean
  private FirstAdminSetupGuard setupGuard;

  private final AtomicBoolean setupOpen = new AtomicBoolean(true);

  @DynamicPropertySource
  static void serverDirectories(DynamicPropertyRegistry registry) {
    DIRECTORIES.register(registry);
  }

  @BeforeEach
  void openSetup() {
    setupOpen.set(true);
    when(setupGuard.isSetupOpen()).thenAnswer(invocation -> setupOpen.get());
  }

  @Test
  void navigate_whenSetupOpen_rendersTranslatedForm() {
    SetupView view = navigate(SetupView.class);

    assertThat($(H1.class).id("setup-title").getText()).isEqualTo("Create the first administrator");
    assertThat($(TextField.class).id("setup-username").getLabel()).isEqualTo("Username");
    assertThat($(PasswordField.class).id("setup-password").getLabel()).isEqualTo("Password");
    assertThat($(PasswordField.class).id("setup-confirm-password").getLabel()).isEqualTo("Confirm password");
    assertThat($(Button.class).id("setup-submit").getText()).isEqualTo("Create administrator");
    assertThat(view.getPageTitle()).isEqualTo("First-time setup · liquibase-ui");
    assertThat($(com.vaadin.flow.component.html.Image.class, $(io.github.liquibaseui.app.ui.BrandLogo.class).id("auth-logo")).all())
        .extracting(com.vaadin.flow.component.html.Image::getSrc)
        .containsExactly(io.github.liquibaseui.app.ui.BrandLogo.MARK, io.github.liquibaseui.app.ui.BrandLogo.MARK_DARK);
    assertThat(view.getClassNames()).contains("lbui-auth-page");
  }

  @Test
  void navigate_whenAUserExists_forwardsToLogin() {
    setupOpen.set(false);

    UI.getCurrent().navigate(SetupView.class);

    assertThat(getCurrentView()).isInstanceOf(LoginView.class);
  }

  @Test
  void submit_whenPasswordsDiffer_showsMismatchWithoutCreatingAccount() {
    navigate(SetupView.class);
    fill("alice", PASSWORD, "different-password-1");

    test($(Button.class).id("setup-submit")).click();

    PasswordField confirm = $(PasswordField.class).id("setup-confirm-password");
    assertThat(confirm.isInvalid()).isTrue();
    assertThat(confirm.getErrorMessage()).isEqualTo("Passwords do not match.");
    verify(setupGuard, never()).createFirstAdmin(anyString(), any());
  }

  @Test
  void submit_whenValid_createsAdminClearsPasswordsAndGoesToLogin() {
    AtomicReference<String> passedPassword = new AtomicReference<>();
    when(setupGuard.createFirstAdmin(eq("Alice"), any())).thenAnswer(invocation -> {
      passedPassword.set(new String(invocation.<char[]>getArgument(1)));
      setupOpen.set(false);
      return UserAccount.create("alice", "$argon2id$hash", Role.ADMIN);
    });
    navigate(SetupView.class);
    PasswordField password = $(PasswordField.class).id("setup-password");
    PasswordField confirm = $(PasswordField.class).id("setup-confirm-password");
    fill("Alice", PASSWORD, PASSWORD);

    test($(Button.class).id("setup-submit")).click();

    assertThat(passedPassword).hasValue(PASSWORD);
    assertThat(password.getValue()).isEmpty();
    assertThat(confirm.getValue()).isEmpty();
    assertThat(getCurrentView()).isInstanceOf(LoginView.class);
    assertThat($(io.github.liquibaseui.app.ui.Banner.class).id("login-setup-complete").isVisible()).isTrue();
  }

  @Test
  void submit_whenUsernameInvalid_marksUsernameWithTranslatedError() {
    when(setupGuard.createFirstAdmin(anyString(), any()))
        .thenThrow(new CoreException(ErrorCode.USERNAME_INVALID, "invalid"));
    navigate(SetupView.class);
    fill("a b", PASSWORD, PASSWORD);

    test($(Button.class).id("setup-submit")).click();

    TextField username = $(TextField.class).id("setup-username");
    assertThat(username.isInvalid()).isTrue();
    assertThat(username.getErrorMessage()).startsWith("Use 3-32 characters");
    assertThat(getCurrentView()).isInstanceOf(SetupView.class);
  }

  @Test
  void submit_whenPasswordViolatesPolicy_marksPasswordWithTranslatedError() {
    when(setupGuard.createFirstAdmin(anyString(), any()))
        .thenThrow(new CoreException(ErrorCode.PASSWORD_POLICY_VIOLATION, "policy"));
    navigate(SetupView.class);
    fill("alice", "short", "short");

    test($(Button.class).id("setup-submit")).click();

    PasswordField password = $(PasswordField.class).id("setup-password");
    assertThat(password.isInvalid()).isTrue();
    assertThat(password.getErrorMessage()).startsWith("The password must be 12-128 characters");
  }

  @Test
  void submit_whenAnotherVisitorFinishedSetupFirst_goesToLogin() {
    when(setupGuard.createFirstAdmin(anyString(), any())).thenAnswer(invocation -> {
      setupOpen.set(false);
      throw new CoreException(ErrorCode.SETUP_ALREADY_COMPLETED, "exists");
    });
    navigate(SetupView.class);
    fill("alice", PASSWORD, PASSWORD);

    test($(Button.class).id("setup-submit")).click();

    assertThat(getCurrentView()).isInstanceOf(LoginView.class);
  }

  private void fill(String username, String password, String confirmation) {
    $(TextField.class).id("setup-username").setValue(username);
    $(PasswordField.class).id("setup-password").setValue(password);
    $(PasswordField.class).id("setup-confirm-password").setValue(confirmation);
  }
}
