package io.github.liquibaseui.app.service;

import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.page.ColorScheme;
import com.vaadin.flow.server.ServiceInitEvent;
import com.vaadin.flow.server.VaadinServiceInitListener;
import io.github.liquibaseui.core.domain.user.UserAccount;
import io.github.liquibaseui.core.service.UserAccountService;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * Per-user light/dark theme (docs/v7/TECH.md §11.1, AC21): a thin service over
 * {@link UserAccountService#changeTheme}. The choice lives on the user record, so it follows the
 * user across sessions and browsers.
 *
 * <p>It is applied through the Aura color scheme of the page ({@link com.vaadin.flow.component.page.Page#setColorScheme}):
 * on every new UI of a signed-in user (a {@link VaadinServiceInitListener}; a login reloads the page,
 * so this covers "on login") and when the user changes it in Settings. Without a signed-in user, or
 * for an unknown one, the app shell's light default stays.
 */
@Component
public class ThemeService implements VaadinServiceInitListener {

  private final UserAccountService userAccountService;

  public ThemeService(UserAccountService userAccountService) {
    this.userAccountService = Objects.requireNonNull(userAccountService, "userAccountService is required");
  }

  @Override
  public void serviceInit(ServiceInitEvent event) {
    event.getSource().addUIInitListener(init -> currentUsername()
        .map(this::themeOf)
        .ifPresent(theme -> apply(init.getUI(), theme)));
  }

  /** The user's stored theme; light for an unknown user. */
  public Theme themeOf(String username) {
    return userAccountService.findByUsername(username)
        .map(account -> Theme.fromId(account.themeId()))
        .orElse(Theme.LIGHT);
  }

  /** Stores {@code theme} on the user's record. */
  public Theme changeTheme(String username, Theme theme) {
    Objects.requireNonNull(theme, "theme is required");
    UserAccount account = userAccountService.findByUsername(username)
        .orElseThrow(() -> new IllegalArgumentException("Unknown user"));
    return Theme.fromId(userAccountService.changeTheme(account.id(), theme.id()).themeId());
  }

  /** Switches {@code ui}'s Aura color scheme. */
  public static void apply(UI ui, Theme theme) {
    Objects.requireNonNull(ui, "ui is required");
    ui.getPage().setColorScheme(theme == Theme.DARK ? ColorScheme.Value.DARK : ColorScheme.Value.LIGHT);
  }

  private static Optional<String> currentUsername() {
    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
    if (authentication == null || authentication instanceof AnonymousAuthenticationToken
        || !authentication.isAuthenticated() || authentication.getName() == null) {
      return Optional.empty();
    }
    return Optional.of(authentication.getName());
  }

  public enum Theme {
    LIGHT(UserAccount.THEME_LIGHT),
    DARK(UserAccount.THEME_DARK);

    private final String id;

    Theme(String id) {
      this.id = id;
    }

    public String id() {
      return id;
    }

    public static Theme fromId(String id) {
      if (id != null && DARK.id.equals(id.trim().toLowerCase(Locale.ROOT))) {
        return DARK;
      }
      return LIGHT;
    }
  }
}
