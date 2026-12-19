package io.github.liquibaseui.app.view.settings;

import static org.assertj.core.api.Assertions.assertThat;

import com.vaadin.browserless.SpringBrowserlessTest;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.badge.Badge;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.card.Card;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.page.ColorScheme;
import com.vaadin.flow.component.radiobutton.RadioButtonGroup;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.PasswordField;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.server.VaadinService;
import com.vaadin.flow.server.VaadinSession;
import io.github.liquibaseui.app.TestServerDirectories;
import io.github.liquibaseui.app.bootstrap.LiquibaseUiApplication;
import io.github.liquibaseui.app.service.ThemeService;
import io.github.liquibaseui.app.ui.BackgroundTasks;
import io.github.liquibaseui.core.domain.user.Role;
import io.github.liquibaseui.core.domain.user.UserAccount;
import io.github.liquibaseui.core.port.SecretStore;
import io.github.liquibaseui.core.port.UserAccountRepository;
import io.github.liquibaseui.core.service.UserAccountService;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.Executor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** FR-V7-03/04, AC5, AC7, AC21: vault unlock with typed errors, per-user theme, user management. */
@SpringBootTest(classes = LiquibaseUiApplication.class)
@Import(SettingsViewTest.InlineBackgroundTasks.class)
class SettingsViewTest extends SpringBrowserlessTest {

  private static final TestServerDirectories DIRECTORIES = TestServerDirectories.create("lbui-settings");
  private static final String MASTER_PASSWORD = "correct-master-password";
  private static final String ADMIN_PASSWORD = "ada-password-123";

  @Autowired
  private UserAccountService users;

  @Autowired
  private UserAccountRepository repository;

  @Autowired
  private SecretStore secretStore;

  @Autowired
  private ThemeService themeService;

  @DynamicPropertySource
  static void serverDirectories(DynamicPropertyRegistry registry) {
    DIRECTORIES.register(registry);
  }

  /** Runs background work inline, so results reach the UI within the test call. */
  @TestConfiguration
  static class InlineBackgroundTasks {
    @Bean
    @Primary
    BackgroundTasks inlineBackgroundTasks() {
      return new BackgroundTasks((Executor) Runnable::run);
    }
  }

  /**
   * ada is the only enabled ADMIN, olivia an enabled OPERATOR, both light and unlocked; any other
   * user from an earlier test is a disabled OPERATOR. A vault exists and is locked.
   */
  @BeforeEach
  void usersAndLockedVault() throws IOException {
    if (users.isSetupOpen()) {
      users.createFirstAdmin("ada", ADMIN_PASSWORD.toCharArray());
      UserAccount ada = users.findByUsername("ada").orElseThrow();
      users.createUser(ada.id(), "olivia", "olivia-password-123".toCharArray(), Role.OPERATOR);
    }
    for (UserAccount account : repository.findAll()) {
      boolean known = List.of("ada", "olivia").contains(account.username());
      repository.update(account
          .withRole(account.username().equals("ada") ? Role.ADMIN : Role.OPERATOR)
          .withEnabled(known)
          .withThemeId(UserAccount.THEME_LIGHT)
          .withLoginStateCleared());
    }
    secretStore.lock();
    Files.deleteIfExists(vaultFile());
    secretStore.unlock(MASTER_PASSWORD.toCharArray(), Duration.ofMinutes(15));
    secretStore.lock();
  }

  @Test
  @WithMockUser(username = "ada", roles = "ADMIN")
  void wrongMasterPassword_isATypedError_andTheVaultStaysLocked() {
    navigate(SettingsView.class);
    assertThat($(Badge.class).id("vault-state").getText()).isEqualTo("Vault locked");
    assertThat($(PasswordField.class).withId("vault-confirm-password").exists()).as("vault exists").isFalse();

    test($(PasswordField.class).id("vault-master-password")).setValue("not-the-password");
    test($(Button.class).id("vault-unlock")).click();

    assertThat(notificationTexts()).containsExactly("The vault password is incorrect.");
    assertThat(secretStore.isUnlocked()).isFalse();
    assertThat($(PasswordField.class).id("vault-master-password").getValue()).as("cleared").isEmpty();
  }

  @Test
  @WithMockUser(username = "ada", roles = "ADMIN")
  void correctMasterPassword_unlocks_andLockLocksAgain() {
    navigate(SettingsView.class);

    test($(PasswordField.class).id("vault-master-password")).setValue(MASTER_PASSWORD);
    test($(Button.class).id("vault-unlock")).click();

    assertThat(secretStore.isUnlocked()).isTrue();
    assertThat($(Badge.class).id("vault-state").getText()).isEqualTo("Vault unlocked");
    test($(Button.class).id("vault-lock")).click();
    assertThat(secretStore.isUnlocked()).isFalse();
    assertThat($(Button.class).withId("vault-unlock").exists()).isTrue();
  }

  @Test
  @WithMockUser(username = "ada", roles = "ADMIN")
  void firstUnlock_createsTheVault_andNeedsTheSamePasswordTwice() throws IOException {
    Files.delete(vaultFile());
    navigate(SettingsView.class);
    assertThat($(PasswordField.class).withId("vault-confirm-password").exists()).isTrue();

    test($(PasswordField.class).id("vault-master-password")).setValue("new-master-password");
    test($(PasswordField.class).id("vault-confirm-password")).setValue("typo-master-password");
    test($(Button.class).id("vault-unlock")).click();
    assertThat($(PasswordField.class).id("vault-confirm-password").isInvalid()).isTrue();
    assertThat(vaultFile()).doesNotExist();

    test($(PasswordField.class).id("vault-master-password")).setValue("new-master-password");
    test($(PasswordField.class).id("vault-confirm-password")).setValue("new-master-password");
    test($(Button.class).id("vault-unlock")).click();

    assertThat(secretStore.isUnlocked()).isTrue();
    assertThat(vaultFile()).exists();
  }

  @Test
  @WithMockUser(username = "olivia", roles = "OPERATOR")
  void theme_isStoredOnTheUser_andAppliedToEveryNewSession() {
    navigate(SettingsView.class);

    test(themeChoice()).selectItem("Dark");

    assertThat(UI.getCurrent().getPage().getColorScheme()).isEqualTo(ColorScheme.Value.DARK);
    assertThat(users.findByUsername("olivia").orElseThrow().themeId()).isEqualTo("dark");
    assertThat(users.findByUsername("ada").orElseThrow().themeId()).as("per user").isEqualTo("light");

    UI nextSession = new UI();
    nextSession.getInternals().setSession(VaadinSession.getCurrent());
    VaadinService.getCurrent().fireUIInitListeners(nextSession);
    assertThat(nextSession.getPage().getColorScheme()).as("applied at sign-in").isEqualTo(ColorScheme.Value.DARK);

    navigate(SettingsView.class);
    assertThat(themeChoice().getValue()).isEqualTo(ThemeService.Theme.DARK);
    assertThat(themeService.themeOf("olivia")).isEqualTo(ThemeService.Theme.DARK);
  }

  @Test
  @WithMockUser(username = "olivia", roles = "OPERATOR")
  void operator_seesOnlyTheThemeSection() {
    navigate(SettingsView.class);

    assertThat($(Card.class).withId("settings-theme").exists()).isTrue();
    assertThat($(Card.class).withId("settings-vault").exists()).isFalse();
    assertThat($(Card.class).withId("settings-users").exists()).isFalse();
    assertThat($(PasswordField.class).exists()).isFalse();
  }

  @Test
  @WithMockUser(username = "ada", roles = "ADMIN")
  void admin_createsAUser_whoseHashIsStored_notThePassword() {
    navigate(SettingsView.class);

    test($(Button.class).id("user-add")).click();
    test($(TextField.class).id("user-create-username")).setValue("Bruno");
    selectRole("ADMIN");
    test($(PasswordField.class).id("user-create-password")).setValue("bruno-password-123");
    test($(PasswordField.class).id("user-create-confirm")).setValue("bruno-password-123");
    test($(Button.class).id("user-create-save")).click();

    assertThat(notificationTexts()).containsExactly("User created.");
    UserAccount bruno = users.findByUsername("bruno").orElseThrow();
    assertThat(bruno.role()).isEqualTo(Role.ADMIN);
    assertThat(bruno.passwordHash()).startsWith("$argon2id$").doesNotContain("bruno-password-123");
    assertThat(userGrid().getListDataView().getItems()).extracting(UserAccount::username).contains("bruno");
  }

  @Test
  @WithMockUser(username = "ada", roles = "ADMIN")
  void lastEnabledAdmin_cannotBeDisabled_andOtherUsersCan() {
    navigate(SettingsView.class);

    clickRowAction("ada", "disable");
    assertThat(notificationTexts()).containsExactly("At least one enabled ADMIN must remain.");
    assertThat(users.findByUsername("ada").orElseThrow().enabled()).isTrue();

    clickRowAction("olivia", "disable");
    assertThat(users.findByUsername("olivia").orElseThrow().enabled()).isFalse();
    clickRowAction("olivia", "enable");
    assertThat(users.findByUsername("olivia").orElseThrow().enabled()).isTrue();
  }

  @Test
  @WithMockUser(username = "ada", roles = "ADMIN")
  void admin_resetsAPassword_andUnlocksALockedAccount() {
    UserAccount olivia = users.findByUsername("olivia").orElseThrow();
    for (int attempt = 0; attempt < 10; attempt++) {
      users.recordLoginFailure(olivia.id());
    }
    assertThat(users.findByUsername("olivia").orElseThrow().requiresAdminUnlock()).isTrue();
    String oldHash = users.findByUsername("olivia").orElseThrow().passwordHash();
    navigate(SettingsView.class);

    clickRowAction("olivia", "unlock");
    assertThat(users.findByUsername("olivia").orElseThrow().lockedUntil()).isNull();

    clickRowAction("olivia", "reset");
    test($(PasswordField.class).id("user-reset-password")).setValue("olivia-new-password");
    test($(PasswordField.class).id("user-reset-confirm")).setValue("olivia-new-password");
    test($(Button.class).id("user-reset-save")).click();
    assertThat(users.findByUsername("olivia").orElseThrow().passwordHash()).isNotEqualTo(oldHash);

    clickRowAction("olivia", "role-admin");
    assertThat(users.findByUsername("olivia").orElseThrow().role()).isEqualTo(Role.ADMIN);
    clickRowAction("olivia", "role-operator");
    assertThat(users.findByUsername("olivia").orElseThrow().role()).isEqualTo(Role.OPERATOR);
  }

  @Test
  @WithMockUser(username = "ada", roles = "ADMIN")
  void everyStringIsTranslated() {
    SettingsView view = navigate(SettingsView.class);

    assertThat(view.getElement().getOuterHTML()).doesNotContain("!settings").doesNotContain("!error");
    assertThat(view.getPageTitle()).isEqualTo("Settings · liquibase-ui");
  }

  // ---- helpers --------------------------------------------------------------------------------

  /** Clicks a row button; component cells exist only once the grid renders them. */
  private void clickRowAction(String username, String action) {
    var grid = test(userGrid());
    for (int row = 0; row < grid.size(); row++) {
      if (grid.getRow(row).username().equals(username)) {
        var actions = grid.getCellComponent(row, "actions");
        Button button = actions.getChildren()
            .filter(child -> child.getId().filter(("user-" + action + "-" + username)::equals).isPresent())
            .map(Button.class::cast)
            .findFirst()
            .orElseThrow(() -> new AssertionError("no " + action + " for " + username));
        test(button).click();
        return;
      }
    }
    throw new AssertionError("no user " + username);
  }

  @SuppressWarnings("unchecked")
  private Grid<UserAccount> userGrid() {
    return (Grid<UserAccount>) $(Grid.class).id("user-grid");
  }

  @SuppressWarnings("unchecked")
  private RadioButtonGroup<ThemeService.Theme> themeChoice() {
    return (RadioButtonGroup<ThemeService.Theme>) $(RadioButtonGroup.class).id("theme-choice");
  }

  @SuppressWarnings("unchecked")
  private void selectRole(String label) {
    test((Select<Role>) $(Select.class).id("user-create-role")).selectItem(label);
  }

  private List<String> notificationTexts() {
    roundTrip();
    return $(Notification.class).all().stream().map(notification -> test(notification).getText()).toList();
  }

  private static Path vaultFile() {
    return DIRECTORIES.dataDir().resolve(SettingsView.VAULT_FILE);
  }

  @Test
  @WithMockUser(username = "ada", roles = "ADMIN")
  void page_carriesItsDesignWidthClass() {
    navigate(SettingsView.class);

    assertThat(getCurrentView().getElement().getClassList()).contains("lbui-page", "lbui-page--narrow")
        .doesNotContain("lbui-page--wide");
  }
}
