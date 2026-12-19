package io.github.liquibaseui.app.view.setup;

import com.vaadin.flow.component.Key;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.formlayout.FormLayout;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H1;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.PasswordField;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.HasDynamicTitle;
import com.vaadin.flow.router.QueryParameters;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.server.auth.AnonymousAllowed;
import io.github.liquibaseui.app.security.FirstAdminSetupGuard;
import io.github.liquibaseui.app.ui.BrandLogo;
import io.github.liquibaseui.app.view.login.LoginView;
import io.github.liquibaseui.core.error.CoreException;
import java.util.Arrays;

/**
 * First-ADMIN setup (docs/v7/TECH.md §5.3). Reachable anonymously only while no user exists: the
 * view forwards to login otherwise, and {@link FirstAdminSetupGuard} re-checks on submit, so a stale
 * form cannot create a second ADMIN. After success the user signs in; there is no auto-login.
 */
@Route(value = "setup", autoLayout = false)
@AnonymousAllowed
public class SetupView extends VerticalLayout implements BeforeEnterObserver, HasDynamicTitle {

  public static final String ROUTE = "setup";

  private final transient FirstAdminSetupGuard setupGuard;
  private final TextField username = new TextField();
  private final PasswordField password = new PasswordField();
  private final PasswordField confirmPassword = new PasswordField();
  private final Button submit = new Button();
  private final Paragraph formError = new Paragraph();

  public SetupView(FirstAdminSetupGuard setupGuard) {
    this.setupGuard = setupGuard;

    H1 title = new H1(getTranslation("setup.title"));
    title.setId("setup-title");
    Paragraph description = new Paragraph(getTranslation("setup.description"));
    description.setId("setup-description");

    username.setId("setup-username");
    username.setLabel(getTranslation("setup.username"));
    username.setHelperText(getTranslation("setup.username.helper"));
    username.setRequired(true);
    username.setAutofocus(true);
    password.setId("setup-password");
    password.setLabel(getTranslation("setup.password"));
    password.setHelperText(getTranslation("setup.password.helper"));
    password.setRequired(true);
    confirmPassword.setId("setup-confirm-password");
    confirmPassword.setLabel(getTranslation("setup.confirmPassword"));
    confirmPassword.setRequired(true);

    formError.setId("setup-error");
    formError.setVisible(false);

    submit.setId("setup-submit");
    submit.setText(getTranslation("setup.submit"));
    submit.addThemeVariants(ButtonVariant.PRIMARY);
    submit.addClickShortcut(Key.ENTER);
    submit.addClickListener(click -> createFirstAdmin());

    FormLayout form = new FormLayout(username, password, confirmPassword);
    form.setMaxWidth("100%");

    setSizeFull();
    setAlignItems(Alignment.CENTER);
    setJustifyContentMode(JustifyContentMode.CENTER);
    addClassName("lbui-auth-page");
    Div card = new Div(BrandLogo.authRow(getTranslation("shell.brand"), getTranslation("shell.subtitle")),
        title, description, form, formError, submit);
    card.addClassName("lbui-auth-card");
    add(card);
  }

  @Override
  public void beforeEnter(BeforeEnterEvent event) {
    if (!setupGuard.isSetupOpen()) {
      event.forwardTo(LoginView.class);
    }
  }

  @Override
  public String getPageTitle() {
    return getTranslation("setup.pageTitle");
  }

  private void createFirstAdmin() {
    clearErrors();
    char[] secret = password.getValue().toCharArray();
    char[] confirmation = confirmPassword.getValue().toCharArray();
    try {
      if (!Arrays.equals(secret, confirmation)) {
        confirmPassword.setErrorMessage(getTranslation("setup.passwordMismatch"));
        confirmPassword.setInvalid(true);
        return;
      }
      setupGuard.createFirstAdmin(username.getValue(), secret);
      password.clear();
      confirmPassword.clear();
      getUI().ifPresent(ui -> ui.navigate(LoginView.ROUTE,
          QueryParameters.of(LoginView.SETUP_COMPLETE_PARAMETER, "")));
    } catch (CoreException failure) {
      showError(failure);
    } finally {
      Arrays.fill(secret, '\0');
      Arrays.fill(confirmation, '\0');
    }
  }

  private void showError(CoreException failure) {
    String message = getTranslation("error." + failure.getCode().name());
    switch (failure.getCode()) {
      case USERNAME_INVALID -> {
        username.setErrorMessage(message);
        username.setInvalid(true);
      }
      case PASSWORD_POLICY_VIOLATION -> {
        password.setErrorMessage(message);
        password.setInvalid(true);
      }
      case SETUP_ALREADY_COMPLETED -> getUI().ifPresent(ui -> ui.navigate(LoginView.class));
      default -> {
        formError.setText(message);
        formError.setVisible(true);
      }
    }
  }

  private void clearErrors() {
    username.setInvalid(false);
    password.setInvalid(false);
    confirmPassword.setInvalid(false);
    formError.setVisible(false);
  }
}
