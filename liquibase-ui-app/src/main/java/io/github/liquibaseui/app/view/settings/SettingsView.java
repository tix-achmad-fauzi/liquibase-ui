package io.github.liquibaseui.app.view.settings;

import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.notification.NotificationVariant;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.HasDynamicTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.spring.security.AuthenticationContext;
import io.github.liquibaseui.app.config.LiquibaseUiProperties;
import io.github.liquibaseui.app.layout.MainLayout;
import io.github.liquibaseui.app.navigation.NavigationRegistry;
import io.github.liquibaseui.app.service.ThemeService;
import io.github.liquibaseui.app.ui.BackgroundTasks;
import io.github.liquibaseui.core.domain.user.Role;
import io.github.liquibaseui.core.domain.user.UserAccount;
import io.github.liquibaseui.core.domain.user.UserId;
import io.github.liquibaseui.core.error.CoreException;
import io.github.liquibaseui.core.error.ErrorCode;
import io.github.liquibaseui.core.port.SecretStore;
import io.github.liquibaseui.core.service.UserAccountService;
import jakarta.annotation.security.PermitAll;
import java.time.Clock;

/**
 * Settings: every user chooses their own light/dark theme; ADMINs also unlock and lock the shared
 * vault and manage users (FR-V7-03, FR-V7-04). OPERATORs get only the theme section: the ADMIN
 * sections are not built for them, and their actions re-check the role server-side.
 */
@Route(value = "settings", layout = MainLayout.class)
@PermitAll
public class SettingsView extends VerticalLayout implements HasDynamicTitle {

  /** Same file name as the vault bean in {@code CoreServiceConfiguration}. */
  static final String VAULT_FILE = "vault.enc";
  static final int NOTIFICATION_DURATION_MS = 3000;

  private final AuthenticationContext authenticationContext;
  private final UserAccountService userAccountService;

  public SettingsView(
      ThemeService themeService,
      UserAccountService userAccountService,
      SecretStore secretStore,
      BackgroundTasks backgroundTasks,
      AuthenticationContext authenticationContext,
      LiquibaseUiProperties properties,
      Clock clock
  ) {
    this.authenticationContext = authenticationContext;
    this.userAccountService = userAccountService;
    setId("screen-settings");
    addClassName("lbui-page");
    setPadding(false);
    setSpacing(false);
    String username = authenticationContext.getPrincipalName().orElse("");
    add(new ThemeSection(themeService, backgroundTasks, username));
    if (isAdmin()) {
      add(new VaultSection(secretStore, backgroundTasks, properties.vaultIdleTimeout(),
          properties.dataDir().resolve(VAULT_FILE), this::requireAdmin, this::notify,
          // The drawer's vault footer refreshes on navigation.
          () -> getUI().ifPresent(ui -> ui.refreshCurrentRoute(false))));
      add(new UsersSection(userAccountService, backgroundTasks, clock, this::actorId, this::notify));
    }
  }

  @Override
  public String getPageTitle() {
    return getTranslation("shell.pageTitle", getTranslation(NavigationRegistry.byId("settings").labelKey()));
  }

  /** The signed-in user's id, for the core service's own role check. */
  private UserId actorId() {
    return authenticationContext.getPrincipalName()
        .flatMap(userAccountService::findByUsername)
        .map(UserAccount::id)
        .orElseThrow(() -> new CoreException(ErrorCode.ACCESS_DENIED, "No signed-in user"));
  }

  private boolean isAdmin() {
    return authenticationContext.hasRole(Role.ADMIN.name());
  }

  /** Server-side role check (hidden sections are not a security boundary); false = denied. */
  private boolean requireAdmin() {
    if (isAdmin()) {
      return true;
    }
    notify("error." + ErrorCode.ACCESS_DENIED.name(), NotificationVariant.ERROR);
    return false;
  }

  private void notify(String key, NotificationVariant variant) {
    Notification notification = new Notification(getTranslation(key), NOTIFICATION_DURATION_MS);
    notification.addThemeVariants(variant);
    notification.open();
  }
}
