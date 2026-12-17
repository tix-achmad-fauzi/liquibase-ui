package io.github.liquibaseui.app.view.settings;

import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.badge.Badge;
import com.vaadin.flow.component.badge.BadgeVariant;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.card.Card;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.GridVariant;
import com.vaadin.flow.component.notification.NotificationVariant;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import io.github.liquibaseui.app.ui.BackgroundTasks;
import io.github.liquibaseui.core.domain.user.Role;
import io.github.liquibaseui.core.domain.user.UserAccount;
import io.github.liquibaseui.core.domain.user.UserId;
import io.github.liquibaseui.core.service.UserAccountService;
import java.time.Clock;
import java.util.Locale;
import java.util.concurrent.Callable;
import java.util.function.BiConsumer;
import java.util.function.Supplier;

/**
 * User management (ADMIN only, FR-V7-03): create users, enable or disable them, unlock a locked
 * account, reset a password and switch the role. Every call goes through {@link UserAccountService}
 * with the acting ADMIN's id, so the role check and the "one enabled ADMIN must remain" rule are
 * enforced server-side; their typed errors become notifications.
 */
class UsersSection extends Composite<Card> {

  private final UserAccountService users;
  private final BackgroundTasks backgroundTasks;
  private final Clock clock;
  private final Supplier<UserId> actor;
  private final BiConsumer<String, NotificationVariant> notifier;
  private final Grid<UserAccount> grid = new Grid<>();

  UsersSection(
      UserAccountService users,
      BackgroundTasks backgroundTasks,
      Clock clock,
      Supplier<UserId> actor,
      BiConsumer<String, NotificationVariant> notifier
  ) {
    this.users = users;
    this.backgroundTasks = backgroundTasks;
    this.clock = clock;
    this.actor = actor;
    this.notifier = notifier;
    Card card = getContent();
    card.addClassName("lbui-panel");
    card.setId("settings-users");
    card.setTitle(getTranslation("settings.users.title"));
    Button add = new Button(getTranslation("settings.users.add"), event -> UserDialogs.create(this, newUser ->
        change(() -> users.createUser(actor.get(), newUser.username(), newUser.password(), newUser.role()),
            "settings.users.created")));
    add.setId("user-add");
    add.addClassName("lbui-button--primary-outline");
    card.setHeaderSuffix(add);

    grid.setId("user-grid");
    grid.addClassName("lbui-table");
    grid.addThemeVariants(GridVariant.AURA_NO_BORDER);
    grid.setAllRowsVisible(true);
    grid.addColumn(UserAccount::username).setKey("username").setHeader(getTranslation("settings.users.username"));
    grid.addColumn(account -> getTranslation("settings.role." + account.role().name())).setKey("role")
        .setHeader(getTranslation("settings.users.role"));
    grid.addComponentColumn(this::statusBadge).setKey("status").setHeader(getTranslation("settings.users.status"));
    grid.addComponentColumn(this::actions).setKey("actions").setAutoWidth(true).setFlexGrow(0);
    card.add(grid);
  }

  @Override
  protected void onAttach(AttachEvent attachEvent) {
    super.onAttach(attachEvent);
    reload();
  }

  Grid<UserAccount> grid() {
    return grid;
  }

  private void reload() {
    backgroundTasks.run(this, () -> users.listUsers(actor.get()), grid::setItems);
  }

  /** Runs one account change off the UI thread, then reloads the list. */
  private void change(Callable<UserAccount> action, String successKey) {
    backgroundTasks.run(this, action, changed -> {
      notifier.accept(successKey, NotificationVariant.SUCCESS);
      reload();
    });
  }

  private Badge statusBadge(UserAccount account) {
    if (account.isLockedAt(clock.instant())) {
      return badge("settings.users.status.locked", BadgeVariant.ERROR);
    }
    return account.enabled()
        ? badge("settings.users.status.enabled", BadgeVariant.SUCCESS)
        : badge("settings.users.status.disabled", BadgeVariant.WARNING);
  }

  private Badge badge(String key, BadgeVariant variant) {
    Badge badge = new Badge(getTranslation(key));
    badge.addThemeVariants(variant);
    return badge;
  }

  private HorizontalLayout actions(UserAccount account) {
    UserId target = account.id();
    String name = account.username();
    HorizontalLayout actions = new HorizontalLayout();
    actions.add(account.enabled()
        ? action("disable", name, () -> change(() -> users.disable(actor.get(), target), "settings.users.disabled"))
        : action("enable", name, () -> change(() -> users.enable(actor.get(), target), "settings.users.enabled")));
    if (account.isLockedAt(clock.instant()) || account.failedLoginCount() > 0) {
      actions.add(action("unlock", name, () -> change(() -> users.unlock(actor.get(), target), "settings.users.unlocked")));
    }
    actions.add(action("reset", name, () -> UserDialogs.resetPassword(this, name, password ->
        change(() -> users.resetPassword(actor.get(), target, password), "settings.users.passwordReset"))));
    Role other = account.role() == Role.ADMIN ? Role.OPERATOR : Role.ADMIN;
    actions.add(action("role-" + other.name().toLowerCase(Locale.ROOT), name,
        () -> change(() -> users.changeRole(actor.get(), target, other), "settings.users.roleChanged")));
    return actions;
  }

  private Button action(String key, String username, Runnable onClick) {
    Button button = new Button(getTranslation("settings.users.action." + key), event -> onClick.run());
    button.setId("user-" + key + "-" + username);
    button.addThemeVariants(ButtonVariant.AURA_TERTIARY);
    return button;
  }
}
