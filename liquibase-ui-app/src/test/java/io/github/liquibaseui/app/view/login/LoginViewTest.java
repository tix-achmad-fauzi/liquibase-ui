package io.github.liquibaseui.app.view.login;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import com.vaadin.browserless.SpringBrowserlessTest;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.html.Image;
import com.vaadin.flow.component.login.LoginForm;
import io.github.liquibaseui.app.TestServerDirectories;
import io.github.liquibaseui.app.bootstrap.LiquibaseUiApplication;
import io.github.liquibaseui.app.security.FirstAdminSetupGuard;
import io.github.liquibaseui.app.ui.Banner;
import io.github.liquibaseui.app.ui.BrandLogo;
import io.github.liquibaseui.app.view.firstlaunch.FirstLaunchView;
import io.github.liquibaseui.app.view.setup.SetupView;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest(classes = LiquibaseUiApplication.class)
class LoginViewTest extends SpringBrowserlessTest {

  private static final TestServerDirectories DIRECTORIES = TestServerDirectories.create("lbui-login-view");

  @MockitoBean
  private FirstAdminSetupGuard setupGuard;

  @DynamicPropertySource
  static void serverDirectories(DynamicPropertyRegistry registry) {
    DIRECTORIES.register(registry);
  }

  @Test
  void navigate_whenUsersExist_rendersTranslatedLoginFormPostingToSpringSecurity() {
    when(setupGuard.isSetupOpen()).thenReturn(false);

    LoginView view = navigate(LoginView.class);

    LoginForm form = $(LoginForm.class).id("login-form");
    assertThat(form.getAction()).isEqualTo("login");
    assertThat(form.isForgotPasswordButtonVisible()).isFalse();
    assertThat(form.isError()).isFalse();
    assertThat($(Banner.class).withId("login-setup-complete").exists()).as("hidden unless setup just finished").isFalse();
    assertThat(view.getPageTitle()).isEqualTo("Sign in · liquibase-ui");
    assertThat($(Image.class, $(BrandLogo.class).id("auth-logo")).all())
        .extracting(Image::getSrc)
        .containsExactly(BrandLogo.MARK, BrandLogo.MARK_DARK);
    assertThat($(com.vaadin.flow.component.html.Span.class).all()).extracting(span -> span.getText())
        .contains("liquibase-ui", "Unofficial community UI");
    assertThat(view.getClassNames()).contains("lbui-auth-page");
  }

  @Test
  void navigate_withErrorParameter_showsGenericError() {
    when(setupGuard.isSetupOpen()).thenReturn(false);

    navigate("login?error", LoginView.class);

    assertThat($(LoginForm.class).id("login-form").isError()).isTrue();
  }

  @Test
  void navigate_afterSetup_showsSetupCompleteMessage() {
    when(setupGuard.isSetupOpen()).thenReturn(false);

    navigate("login?setup-complete", LoginView.class);

    Banner message = $(Banner.class).id("login-setup-complete");
    assertThat(message.isVisible()).isTrue();
    assertThat(message.kind()).isEqualTo(Banner.Kind.SUCCESS);
    assertThat(message.getElement().getTextRecursively()).contains("Administrator account created. Sign in to continue.");
  }

  @Test
  void navigate_whenNoUserExists_forwardsToSetup() {
    when(setupGuard.isSetupOpen()).thenReturn(true);

    UI.getCurrent().navigate(LoginView.class);

    assertThat(getCurrentView()).isInstanceOf(SetupView.class);
  }

  @Test
  @WithMockUser(username = "alice", roles = "OPERATOR")
  void navigate_whenAlreadyAuthenticated_forwardsToStartPage() {
    when(setupGuard.isSetupOpen()).thenReturn(false);

    UI.getCurrent().navigate(LoginView.class);

    assertThat(getCurrentView()).isInstanceOf(FirstLaunchView.class);
  }
}
