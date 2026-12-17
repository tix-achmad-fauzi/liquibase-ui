package io.github.liquibaseui.app.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.github.liquibaseui.core.domain.user.Role;
import io.github.liquibaseui.core.domain.user.UserAccount;
import io.github.liquibaseui.core.service.UserAccountService;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class ThemeServiceTest {

  private final UserAccountService users = mock(UserAccountService.class);
  private final ThemeService service = new ThemeService(users);

  @Test
  void themeOf_readsTheUserRecord_andDefaultsToLight() {
    UserAccount ada = UserAccount.create("ada", "hash", Role.ADMIN).withThemeId(UserAccount.THEME_DARK);
    when(users.findByUsername("ada")).thenReturn(Optional.of(ada));
    when(users.findByUsername("nobody")).thenReturn(Optional.empty());

    assertThat(service.themeOf("ada")).isEqualTo(ThemeService.Theme.DARK);
    assertThat(service.themeOf("nobody")).isEqualTo(ThemeService.Theme.LIGHT);
  }

  @Test
  void changeTheme_storesTheChoiceOnTheUser() {
    UserAccount ada = UserAccount.create("ada", "hash", Role.ADMIN);
    when(users.findByUsername("ada")).thenReturn(Optional.of(ada));
    when(users.changeTheme(ada.id(), "dark")).thenReturn(ada.withThemeId(UserAccount.THEME_DARK));

    assertThat(service.changeTheme("ada", ThemeService.Theme.DARK)).isEqualTo(ThemeService.Theme.DARK);
    verify(users).changeTheme(ada.id(), "dark");
  }

  @Test
  void changeTheme_whenNull_throws() {
    assertThatThrownBy(() -> service.changeTheme("ada", null)).isInstanceOf(NullPointerException.class);
  }

  @Test
  void fromId_whenUnknownOrNull_fallsBackToLight() {
    assertThat(ThemeService.Theme.fromId(null)).isEqualTo(ThemeService.Theme.LIGHT);
    assertThat(ThemeService.Theme.fromId("solarized")).isEqualTo(ThemeService.Theme.LIGHT);
    assertThat(ThemeService.Theme.fromId(" DARK ")).isEqualTo(ThemeService.Theme.DARK);
  }
}
