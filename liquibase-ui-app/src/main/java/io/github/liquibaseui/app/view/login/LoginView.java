package io.github.liquibaseui.app.view.login;

import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.login.LoginForm;
import com.vaadin.flow.component.login.LoginI18n;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.HasDynamicTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.server.auth.AnonymousAllowed;
import com.vaadin.flow.spring.security.AuthenticationContext;
import io.github.liquibaseui.app.security.FirstAdminSetupGuard;
import io.github.liquibaseui.app.ui.BrandLogo;
import io.github.liquibaseui.app.view.setup.SetupView;
import java.util.List;
import java.util.Map;

/**
 * Form login (docs/v7/TECH.md §5.1). The form posts to Spring Security's {@code /login}; every
 * failure shows the same generic message. A fresh install with no users forwards to setup, and an
 * already signed-in user forwards to the start page.
 */
@Route(value = "login", autoLayout = false)
@AnonymousAllowed
public class LoginView extends VerticalLayout implements BeforeEnterObserver, HasDynamicTitle {

  public static final String ROUTE = "login";
  public static final String SETUP_COMPLETE_PARAMETER = "setup-complete";
  static final String ERROR_PARAMETER = "error";

  private final transient FirstAdminSetupGuard setupGuard;
  private final transient AuthenticationContext authenticationContext;
  private final LoginForm form = new LoginForm();
  private final Paragraph setupComplete = new Paragraph();

  public LoginView(FirstAdminSetupGuard setupGuard, AuthenticationContext authenticationContext) {
    this.setupGuard = setupGuard;
    this.authenticationContext = authenticationContext;

    form.setId("login-form");
    form.setI18n(loginI18n());
    form.setAction(ROUTE);
    form.setForgotPasswordButtonVisible(false);

    setupComplete.setId("login-setup-complete");
    setupComplete.setText(getTranslation("login.setupComplete"));
    setupComplete.setVisible(false);

    setSizeFull();
    setAlignItems(Alignment.CENTER);
    setJustifyContentMode(JustifyContentMode.CENTER);
    BrandLogo brand = new BrandLogo();
    brand.setId("auth-logo");
    brand.addClassName("lbui-auth-brand");
    Span subtitle = new Span(getTranslation("shell.subtitle"));
    subtitle.addClassName("lbui-text-secondary");
    Div card = new Div(brand, subtitle, setupComplete, form);
    card.addClassName("lbui-auth-card");
    add(card);
  }

  @Override
  public void beforeEnter(BeforeEnterEvent event) {
    if (setupGuard.isSetupOpen()) {
      event.forwardTo(SetupView.class);
      return;
    }
    if (authenticationContext.isAuthenticated()) {
      event.forwardTo("");
      return;
    }
    Map<String, List<String>> parameters = event.getLocation().getQueryParameters().getParameters();
    form.setError(parameters.containsKey(ERROR_PARAMETER));
    setupComplete.setVisible(parameters.containsKey(SETUP_COMPLETE_PARAMETER));
  }

  @Override
  public String getPageTitle() {
    return getTranslation("login.pageTitle");
  }

  LoginForm form() {
    return form;
  }

  private LoginI18n loginI18n() {
    LoginI18n i18n = LoginI18n.createDefault();
    LoginI18n.Form texts = i18n.getForm();
    texts.setTitle(getTranslation("login.title"));
    texts.setUsername(getTranslation("login.username"));
    texts.setPassword(getTranslation("login.password"));
    texts.setSubmit(getTranslation("login.submit"));
    LoginI18n.ErrorMessage error = i18n.getErrorMessage();
    error.setTitle(getTranslation("login.error.title"));
    error.setMessage(getTranslation("login.error.message"));
    i18n.setAdditionalInformation(null);
    return i18n;
  }
}
